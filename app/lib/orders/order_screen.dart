import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../admin/tables_api.dart';
import '../api/api_client.dart';
import '../customers/customer_api.dart';
import '../customers/customer_models.dart';
import '../customers/customer_picker.dart';
import '../invoices/invoice_api.dart';
import '../menu/menu_api.dart';
import '../menu/menu_browser.dart';
import '../menu/menu_models.dart';
import 'order_api.dart';
import 'order_models.dart';
import 'polling.dart';
import 'table_group_prefs.dart';
import 'text_dialog.dart';

final _tableLabel = RegExp(r'^[A-Za-z0-9]{1,10}$');

/// Shown when sending failed for lack of a connection.
const sendMaybeFailedMessage =
    'Connection lost: the order may or may not have arrived. Sending again is safe and cannot '
    'create a second order.';

/// Taking an order: pick or type the table, tap menu tiles to build the order on
/// this device, adjust quantities and notes, and send it in one go. After a
/// successful send the screen is empty again; the order is in the history.
///
/// The order target follows the features (spec order-taking): a table while
/// [tables] is on; a customer while [customerApi] is set (customers on),
/// required when there are no tables and optional otherwise; neither for a
/// counter sale. With [invoiceApi] set (invoices on) and a customer, the main
/// button sends the order and issues its invoice in two steps, each with its
/// own idempotency key (spec invoicing, "Confirm and invoice in one step").
///
/// With table groups, tabs filter the table chips by group; the screen opens on
/// the waiter's favorite group from [groupPrefs] (change add-table-groups,
/// design D5). A typed table is still matched against all tables.
class OrderScreen extends StatefulWidget {
  const OrderScreen({
    super.key,
    required this.orderApi,
    required this.menuApi,
    required this.tablesApi,
    this.tables = true,
    this.groupPrefs,
    this.customerApi,
    this.invoiceApi,
    this.sendTerm = 'Send',
  });

  final OrderApi orderApi;
  final MenuApi menuApi;
  final TablesApi tablesApi;

  /// Whether orders belong to a table (feature `tables`).
  final bool tables;

  /// The logged-in user's favorite table group on this device.
  final TableGroupPrefs? groupPrefs;
  final CustomerApi? customerApi;
  final InvoiceApi? invoiceApi;

  /// The configured term for sending an order, e.g. "Send" or "Confirm".
  final String sendTerm;

  @override
  State<OrderScreen> createState() => _OrderScreenState();
}

class _OrderScreenState extends State<OrderScreen> with Polling {
  final _table = TextEditingController();
  final _lines = <DraftLine>[];

  /// Phone layout: the lines list can be shorter than the draft, so a newly
  /// added line is scrolled into view.
  final _linesScroll = ScrollController();
  List<MenuCategoryData>? _menu;
  List<TableData> _tables = const [];
  List<TableGroupData> _groups = const [];

  /// The selected group tab; null is "All". Screen state only: sending does
  /// not change it (design D5).
  int? _selectedGroupId;
  int? _favoriteGroupId;
  bool _favoriteLoaded = false;
  bool _tablesLoaded = false;
  String? _error;
  String? _tableError;

  /// Why the last send failed. Shown next to the send button rather than in a
  /// snack bar, which would cover the button needed to try again.
  String? _sendError;
  bool _offline = false;
  bool _sending = false;

  /// Kept while the draft is unchanged, so retrying a send whose answer was
  /// lost cannot create a second order (design D5).
  String? _sendKey;

  bool get _withCustomers => widget.customerApi != null;

  /// Without tables every order needs a customer while customers are on.
  bool get _customerRequired => _withCustomers && !widget.tables;

  /// Whether the main button also issues the invoice.
  /// Whether the main button also issues the invoice: with a customer (or where one is required). Without
  /// customer, invoicing is the secondary action (change invoices-without-customer, design D6).
  bool get _invoiceOnSend => widget.invoiceApi != null && (_customerRequired || _customer != null);

  bool get _invoicing => widget.invoiceApi != null;

  /// The customer of the order being built, while customers are on.
  CustomerData? _customer;
  String? _customerError;

  @override
  void initState() {
    super.initState();
    poll();
    _loadFavorite();
  }

  /// A new screen (app start or login) opens on the stored favorite.
  Future<void> _loadFavorite() async {
    int? favorite;
    try {
      favorite = await widget.groupPrefs?.loadFavorite();
    } on Exception {
      favorite = null;
    }
    if (!mounted) return;
    setState(() {
      _favoriteGroupId = favorite;
      _selectedGroupId = favorite;
      _favoriteLoaded = true;
      _dropHiddenGroup();
    });
  }

  /// Groups with at least one active table, in admin order; only these get a tab.
  List<TableGroupData> get _shownGroups => [
    for (final g in _groups)
      if (_tables.any((t) => t.groupId == g.id)) g,
  ];

  /// Falls back to "All" when the selected group is no longer shown. The
  /// stored favorite stays, so it applies again if the group comes back.
  void _dropHiddenGroup() {
    if (!_favoriteLoaded || !_tablesLoaded) return;
    final selected = _selectedGroupId;
    if (selected != null && !_shownGroups.any((g) => g.id == selected)) _selectedGroupId = null;
  }

  void _selectGroup(int? groupId) => setState(() => _selectedGroupId = groupId);

  /// Saves [groupId] as favorite and selects it, without touching the draft.
  void _setFavorite(int groupId) {
    setState(() {
      _favoriteGroupId = groupId;
      _selectedGroupId = groupId;
    });
    widget.groupPrefs?.saveFavorite(groupId);
  }

  @override
  void dispose() {
    _table.dispose();
    _linesScroll.dispose();
    super.dispose();
  }

  /// Keeps the menu and the tables current and notices when the server is
  /// unreachable.
  @override
  Future<void> poll() async {
    try {
      final menu = await widget.menuApi.load();
      // No table list while tables are off (spec business-features).
      final tables = widget.tables ? await widget.tablesApi.active() : const <TableData>[];
      final groups = widget.tables
          ? await widget.tablesApi.groups()
          : const <TableGroupData>[];
      if (mounted) {
        setState(() {
          _menu = menu;
          _tables = tables;
          _groups = groups;
          _tablesLoaded = true;
          _dropHiddenGroup();
          _offline = false;
          _error = null;
        });
      }
    } on ApiError catch (e) {
      if (!mounted) return;
      setState(() {
        _offline = e.isConnectionError;
        if (!e.isConnectionError || _menu == null) _error = e.message;
      });
    }
  }

  /// Applies a change to the draft. Any change means a new order for the
  /// server, so it needs a new idempotency key.
  void _edit(VoidCallback change) {
    // The confirmation of the previous order would cover the send button.
    ScaffoldMessenger.of(context).hideCurrentSnackBar();
    setState(() {
      change();
      _sendKey = null;
      _sendError = null;
    });
  }

  void _addItem(MenuItemData item) {
    _edit(() {
      // Tapping a tile again raises the quantity of its line, unless that line
      // has a note (then it is a different request from the guest).
      final existing = _lines.where((l) => l.item.id == item.id && l.note == null && l.qty < 99);
      if (existing.isEmpty) {
        _lines.add(DraftLine(item));
        WidgetsBinding.instance.addPostFrameCallback((_) {
          if (_linesScroll.hasClients) _linesScroll.jumpTo(_linesScroll.position.maxScrollExtent);
        });
      } else {
        existing.first.qty++;
      }
    });
  }

  void _pickTable(TableData table) {
    _edit(() {
      _table.text = table.number;
      _tableError = null;
    });
  }

  Future<void> _editNote(DraftLine line) async {
    final note = await showDialog<String>(
      context: context,
      builder: (_) => TextDialog(
        title: 'Note for ${line.item.name}',
        label: 'Note',
        initial: line.note,
        action: 'Save',
      ),
    );
    if (note == null) return;
    _edit(() => line.note = note.isEmpty ? null : note);
  }

  Future<void> _pickCustomer() async {
    final picked = await showDialog<CustomerData>(
      context: context,
      builder: (_) => CustomerPickerDialog(api: widget.customerApi!),
    );
    if (picked == null) return;
    _edit(() {
      _customer = picked;
      _customerError = null;
    });
  }

  /// Sends the order and, with [invoice], issues its invoice. If the order is
  /// sent but the invoice fails, the order stays sent and the reason is shown;
  /// the invoice can be issued later from the history.
  Future<void> _send({required bool invoice}) async {
    final table = _table.text.trim();
    final customer = _customer;
    var valid = true;
    if (widget.tables && !_tableLabel.hasMatch(table)) {
      setState(() => _tableError = '1 to 10 letters or digits');
      valid = false;
    }
    if (_customerRequired && customer == null) {
      setState(() => _customerError = 'Choose a customer');
      valid = false;
    }
    if (!valid) return;
    setState(() {
      _tableError = null;
      _customerError = null;
      _sendError = null;
      _sending = true;
    });
    final key = _sendKey ??= newIdempotencyKey();
    try {
      final order = await widget.orderApi.send(
        List.of(_lines),
        key,
        tableLabel: widget.tables ? table : null,
        customerId: customer?.id,
      );
      if (!mounted) return;
      setState(() {
        _lines.clear();
        _table.clear();
        _customer = null;
        _sendKey = null;
        _offline = false;
      });
      final what = order.tableLabel != null
          ? 'Order for table ${order.tableLabel}'
          : customer != null
          ? 'Order for ${customer.name}'
          : 'Order';
      if (!invoice) {
        _message('$what ${_pastTense(widget.sendTerm)}');
        return;
      }
      try {
        final issued = await widget.invoiceApi!.issue(order.id, newIdempotencyKey());
        if (!mounted) return;
        final receipt = issued.receipt;
        _message(
          issued.receipts.isEmpty
              ? 'Invoice ${issued.number} issued, but no receipt was printed: no printer has '
                    'receipts switched on'
              : issued.noReceiptPrinted
              ? 'Invoice ${issued.number} issued, but no receipt was printed: ${receipt?.error}'
              : 'Invoice ${issued.number} issued',
        );
      } on ApiError catch (e) {
        if (!mounted) return;
        setState(() {
          _sendError =
              '$what ${_pastTense(widget.sendTerm)}, but the invoice was not issued: '
              '${e.message}. Issue it from the history.';
        });
      }
    } on ApiError catch (e) {
      if (!mounted) return;
      final inactive = (e.details['inactiveMenuItemIds'] as List?)?.cast<int>();
      if (inactive != null) {
        _edit(() => _lines.removeWhere((l) => inactive.contains(l.item.id)));
        await poll();
      }
      setState(() {
        if (e.isConnectionError) _offline = true;
        if (e.details['inactiveCustomerId'] != null) {
          _customer = null;
          _customerError = e.message;
        } else if (e.fieldErrors['customerId'] != null) {
          _customerError = e.fieldErrors['customerId'];
        } else if (e.fieldErrors['tableLabel'] != null) {
          _tableError = e.fieldErrors['tableLabel'];
        } else {
          // The answer may have been lost after the order arrived. The kept
          // idempotency key makes sending again safe (spec order-taking,
          // "Clear message when sending may have failed").
          _sendError = e.isConnectionError ? sendMaybeFailedMessage : e.message;
        }
      });
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  /// "Send" -> "sent", "Confirm" -> "confirmed"; other terms read "done".
  static String _pastTense(String term) => switch (term.toLowerCase()) {
    'send' => 'sent',
    'confirm' => 'confirmed',
    'sell' => 'sold',
    _ => 'done',
  };

  void _message(String text) =>
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(text)));

  @override
  Widget build(BuildContext context) {
    final menu = _menu;
    final wide = MediaQuery.sizeOf(context).width >= 720;

    Widget body;
    if (_error != null && menu == null) {
      body = Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(_error!),
            TextButton(
              onPressed: () {
                setState(() => _error = null);
                poll();
              },
              child: const Text('Retry'),
            ),
          ],
        ),
      );
    } else if (menu == null) {
      body = const Center(child: CircularProgressIndicator());
    } else {
      final browser = MenuBrowser(
        categories: menu,
        imageUrl: widget.menuApi.imageUrl,
        onItemTap: _sending ? null : _addItem,
      );
      final groups = _shownGroups;
      final selectedGroup = groups.any((g) => g.id == _selectedGroupId) ? _selectedGroupId : null;
      Widget panel({double? maxLinesHeight}) => _DraftPanel(
        compact: !wide,
        maxLinesHeight: maxLinesHeight,
        linesScroll: _linesScroll,
        showTable: widget.tables,
        table: _table,
        tables: selectedGroup == null
            ? _tables
            : [
                for (final t in _tables)
                  if (t.groupId == selectedGroup) t,
              ],
        groups: groups,
        selectedGroupId: selectedGroup,
        favoriteGroupId: _favoriteGroupId,
        onSelectGroup: _selectGroup,
        onFavoriteGroup: _setFavorite,
        onPickTable: _pickTable,
        // A different table is a different order, like a changed line.
        onTableChanged: () => _edit(() {}),
        customer: _withCustomers
            ? _CustomerField(
                customer: _customer,
                required: _customerRequired,
                error: _customerError,
                onTap: _sending ? null : _pickCustomer,
                onClear: _customerRequired || _sending ? null : () => _edit(() => _customer = null),
              )
            : null,
        sendTerm: widget.sendTerm,
        invoiceOnSend: _invoiceOnSend,
        // The other choice next to the main button: send only, or send and invoice.
        onSecondary: _invoicing ? () => _send(invoice: !_invoiceOnSend) : null,
        tableError: _tableError,
        sendError: _sendError,
        lines: _lines,
        offline: _offline,
        sending: _sending,
        onSend: () => _send(invoice: _invoiceOnSend),
        onQty: (line, qty) => _edit(() => line.qty = qty),
        onRemove: (line) => _edit(() => _lines.remove(line)),
        onNote: _editNote,
      );
      body = wide
          ? Row(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Expanded(child: browser),
                const VerticalDivider(width: 1),
                SizedBox(width: 400, child: panel()),
              ],
            )
          // Phone: the menu gets the space the draft does not need. The lines
          // grow with the draft up to a share of the height, then scroll.
          : LayoutBuilder(
              builder: (context, constraints) => Column(
                children: [
                  Expanded(child: browser),
                  const Divider(height: 1),
                  panel(maxLinesHeight: constraints.maxHeight * 0.3),
                ],
              ),
            );
    }

    return Column(
      children: [
        if (_offline) const NoConnectionBanner(),
        Expanded(child: body),
      ],
    );
  }
}

class _DraftPanel extends StatelessWidget {
  const _DraftPanel({
    required this.compact,
    this.maxLinesHeight,
    required this.linesScroll,
    required this.table,
    required this.tables,
    required this.groups,
    required this.selectedGroupId,
    required this.favoriteGroupId,
    required this.onSelectGroup,
    required this.onFavoriteGroup,
    required this.onPickTable,
    required this.onTableChanged,
    required this.tableError,
    required this.sendError,
    required this.lines,
    required this.offline,
    required this.sending,
    required this.onSend,
    required this.onQty,
    required this.onRemove,
    required this.onNote,
    required this.showTable,
    required this.sendTerm,
    required this.invoiceOnSend,
    this.customer,
    this.onSecondary,
  });

  /// Whether the order needs a table (feature `tables`).
  final bool showTable;

  /// While customers are on: picks the order's customer.
  final Widget? customer;

  /// The configured term for sending, e.g. "Send" or "Confirm".
  final String sendTerm;

  /// The main button also issues the invoice.
  final bool invoiceOnSend;

  /// While invoices are on: the other choice, "send only" when the main button
  /// invoices, otherwise "send and invoice".
  final VoidCallback? onSecondary;

  /// Phone layout: the panel only takes the height it needs, the group tabs
  /// get their own row, and the table field and the table chips share one row.
  final bool compact;

  /// Phone layout: the lines list scrolls beyond this height.
  final double? maxLinesHeight;
  final ScrollController linesScroll;
  final TextEditingController table;
  /// The tables of the selected group, or all active tables.
  final List<TableData> tables;

  /// The groups that get a tab; empty means no tabs.
  final List<TableGroupData> groups;
  final int? selectedGroupId;
  final int? favoriteGroupId;
  final void Function(int? groupId) onSelectGroup;
  final void Function(int groupId) onFavoriteGroup;
  final void Function(TableData table) onPickTable;
  final VoidCallback onTableChanged;
  final String? tableError;
  final String? sendError;
  final List<DraftLine> lines;
  final bool offline;
  final bool sending;
  final VoidCallback onSend;
  final void Function(DraftLine line, int qty) onQty;
  final void Function(DraftLine line) onRemove;
  final void Function(DraftLine line) onNote;

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    final total = lines.fold(0, (sum, l) => sum + l.totalRappen);
    final count = lines.fold(0, (sum, l) => sum + l.qty);
    // Narrow on all sizes, sized for 10 characters (design D6).
    final tableField = SizedBox(
      width: 110,
      child: TextField(
        key: const Key('table-input'),
        controller: table,
        enabled: !sending,
        onChanged: (_) => onTableChanged(),
        decoration: InputDecoration(
          labelText: 'Table',
          errorText: tableError,
          errorMaxLines: 3,
          border: const OutlineInputBorder(),
        ),
        textCapitalization: TextCapitalization.characters,
        inputFormatters: [LengthLimitingTextInputFormatter(10)],
      ),
    );
    final picker = !showTable || tables.isEmpty
        ? null
        : _TablePicker(
            tables: tables,
            selected: table,
            singleRow: compact,
            onPick: sending ? null : onPickTable,
          );
    final tabs = !showTable || groups.isEmpty
        ? null
        : _GroupTabs(
            groups: groups,
            selectedId: selectedGroupId,
            favoriteId: favoriteGroupId,
            onSelect: onSelectGroup,
            onFavorite: onFavoriteGroup,
          );
    final tiles = [
      for (final (i, line) in lines.indexed)
        _DraftLineTile(
          index: i,
          line: line,
          dense: compact,
          enabled: !sending,
          onQty: onQty,
          onRemove: onRemove,
          onNote: onNote,
        ),
    ];
    return Column(
      key: const Key('order-panel'),
      mainAxisSize: compact ? MainAxisSize.min : MainAxisSize.max,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (customer != null)
          Padding(padding: const EdgeInsets.fromLTRB(16, 12, 16, 4), child: customer),
        if (!showTable)
          const SizedBox.shrink()
        else if (compact) ...[
          // Phone: [tabs] [star], then [field] [chips].
          if (tabs != null) Padding(padding: const EdgeInsets.only(left: 16, top: 8), child: tabs),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 0, 4),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                tableField,
                if (picker != null) ...[const SizedBox(width: 8), Expanded(child: picker)],
              ],
            ),
          ),
        ] else if (tabs != null) ...[
          // Tablet: [field] [tabs] [star], then the chips of the selected group.
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 0, 4),
            child: Row(
              children: [
                tableField,
                const SizedBox(width: 8),
                Expanded(child: tabs),
              ],
            ),
          ),
          ?picker,
        ] else
          // Tablet without tabs: [field] [chips].
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 0, 4),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                tableField,
                if (picker != null) Expanded(child: picker),
              ],
            ),
          ),
        if (!compact)
          Expanded(
            child: lines.isEmpty
                ? const Center(child: Text('Tap items to add them.'))
                : ListView(children: tiles),
          )
        else if (lines.isNotEmpty)
          ConstrainedBox(
            constraints: BoxConstraints(maxHeight: maxLinesHeight ?? double.infinity),
            child: ListView(
              key: const Key('draft-lines'),
              controller: linesScroll,
              shrinkWrap: true,
              children: tiles,
            ),
          ),
        const Divider(height: 1),
        if (sendError != null)
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
            child: Text(
              sendError!,
              key: const Key('send-error'),
              style: TextStyle(color: Theme.of(context).colorScheme.error),
            ),
          ),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
          child: Row(
            children: [
              Text('Total', style: text.titleMedium),
              const Spacer(),
              Text('CHF ${chf(total)}', key: const Key('order-total'), style: text.titleLarge),
            ],
          ),
        ),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 16),
          child: SizedBox(
            height: 52,
            child: FilledButton.icon(
              key: const Key('order-send'),
              onPressed: !offline && !sending && lines.isNotEmpty ? onSend : null,
              icon: sending
                  ? const SizedBox.square(
                      dimension: 18,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.send),
              label: Text(
                sending
                    ? '$sendTerm…'
                    : lines.isEmpty
                    ? 'Nothing to ${sendTerm.toLowerCase()}'
                    : invoiceOnSend
                    ? '$sendTerm and invoice ($count)'
                    : '$sendTerm ($count)',
              ),
            ),
          ),
        ),
        if (onSecondary != null)
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
            child: TextButton(
              key: const Key('order-confirm-only'),
              onPressed: !offline && !sending && lines.isNotEmpty ? onSecondary : null,
              child: Text(
                invoiceOnSend ? '$sendTerm only, invoice later' : '$sendTerm and invoice',
              ),
            ),
          ),
      ],
    );
  }
}

/// The configured tables as chips. The table field stays as the fallback;
/// typing a table's number selects its chip as well. Many tables scroll
/// instead of pushing the order lines and the send button off the screen.
class _TablePicker extends StatelessWidget {
  const _TablePicker({
    required this.tables,
    required this.selected,
    required this.singleRow,
    required this.onPick,
  });

  final List<TableData> tables;
  final TextEditingController selected;

  /// One horizontally scrolling row (phone) instead of wrapping rows.
  final bool singleRow;
  final void Function(TableData table)? onPick;

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    return ValueListenableBuilder(
      valueListenable: selected,
      builder: (context, value, _) {
        final current = value.text.trim().toUpperCase();
        final chips = [
          for (final t in tables)
            ChoiceChip(
              key: Key('table-chip-${t.number}'),
              selected: t.number == current,
              showCheckmark: false,
              onSelected: onPick == null ? null : (_) => onPick!(t),
              label: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(t.number, style: text.titleMedium),
                  if (t.name != null) Text(t.name!, style: text.labelSmall),
                ],
              ),
            ),
        ];
        if (singleRow) {
          return SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            padding: const EdgeInsets.only(right: 16),
            child: Row(spacing: 8, children: chips),
          );
        }
        return ConstrainedBox(
          constraints: const BoxConstraints(maxHeight: 150),
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
            child: Wrap(spacing: 8, runSpacing: 8, children: chips),
          ),
        );
      },
    );
  }
}

/// "All" plus a tab per group, and the star that marks the selected group as
/// the waiter's favorite. A long press on a tab makes it the favorite as well.
class _GroupTabs extends StatelessWidget {
  const _GroupTabs({
    required this.groups,
    required this.selectedId,
    required this.favoriteId,
    required this.onSelect,
    required this.onFavorite,
  });

  final List<TableGroupData> groups;

  /// Null is "All".
  final int? selectedId;
  final int? favoriteId;
  final void Function(int? groupId) onSelect;
  final void Function(int groupId) onFavorite;

  @override
  Widget build(BuildContext context) {
    final selected = selectedId;
    final isFavorite = selected != null && selected == favoriteId;
    return Row(
      children: [
        Expanded(
          child: SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: Row(
              spacing: 8,
              children: [
                ChoiceChip(
                  key: const Key('table-group-all'),
                  label: const Text('All'),
                  selected: selected == null,
                  showCheckmark: false,
                  onSelected: (_) => onSelect(null),
                ),
                for (final g in groups)
                  GestureDetector(
                    onLongPress: () => onFavorite(g.id),
                    child: ChoiceChip(
                      key: Key('table-group-${g.id}'),
                      label: Text(g.name),
                      avatar: g.id == favoriteId ? const Icon(Icons.star, size: 18) : null,
                      selected: selected == g.id,
                      showCheckmark: false,
                      onSelected: (_) => onSelect(g.id),
                    ),
                  ),
              ],
            ),
          ),
        ),
        IconButton(
          key: const Key('table-group-favorite'),
          tooltip: isFavorite ? 'Favorite group' : 'Make this group my favorite',
          icon: Icon(isFavorite ? Icons.star : Icons.star_border),
          onPressed: selected == null || isFavorite ? null : () => onFavorite(selected),
        ),
      ],
    );
  }
}

class _DraftLineTile extends StatelessWidget {
  const _DraftLineTile({
    required this.index,
    required this.line,
    this.dense = false,
    required this.enabled,
    required this.onQty,
    required this.onRemove,
    required this.onNote,
  });

  /// Position in the draft; draft lines have no server id yet.
  final int index;
  final DraftLine line;

  /// Phone layout: tighter spacing, so long names keep some room next to the
  /// buttons.
  final bool dense;
  final bool enabled;
  final void Function(DraftLine line, int qty) onQty;
  final void Function(DraftLine line) onRemove;
  final void Function(DraftLine line) onNote;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      key: Key('draft-line-$index'),
      visualDensity: dense ? VisualDensity.compact : null,
      contentPadding: dense ? const EdgeInsets.only(left: 16, right: 4) : null,
      horizontalTitleGap: dense ? 8 : null,
      title: Text(line.item.name, maxLines: 2, overflow: TextOverflow.ellipsis),
      subtitle: line.note == null ? null : Text(line.note!),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          IconButton(
            key: Key('line-dec-$index'),
            tooltip: 'One less',
            icon: const Icon(Icons.remove_circle_outline),
            onPressed: enabled && line.qty > 1 ? () => onQty(line, line.qty - 1) : null,
          ),
          Text('${line.qty}', key: Key('line-qty-$index')),
          IconButton(
            key: Key('line-inc-$index'),
            tooltip: 'One more',
            icon: const Icon(Icons.add_circle_outline),
            onPressed: enabled && line.qty < 99 ? () => onQty(line, line.qty + 1) : null,
          ),
          IconButton(
            key: Key('line-note-$index'),
            tooltip: 'Note',
            icon: const Icon(Icons.edit_note),
            onPressed: enabled ? () => onNote(line) : null,
          ),
          IconButton(
            key: Key('line-remove-$index'),
            tooltip: 'Remove',
            icon: const Icon(Icons.delete_outline),
            onPressed: enabled ? () => onRemove(line) : null,
          ),
        ],
      ),
    );
  }
}

/// The customer of the order, tap to pick another. Optional customers can be
/// removed again.
class _CustomerField extends StatelessWidget {
  const _CustomerField({
    required this.customer,
    required this.required,
    required this.error,
    required this.onTap,
    this.onClear,
  });

  final CustomerData? customer;
  final bool required;
  final String? error;
  final VoidCallback? onTap;
  final VoidCallback? onClear;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      key: const Key('order-customer'),
      onTap: onTap,
      child: InputDecorator(
        decoration: InputDecoration(
          labelText: required ? 'Customer' : 'Customer (optional)',
          errorText: error,
          prefixIcon: const Icon(Icons.person),
          suffixIcon: customer != null && onClear != null
              ? IconButton(
                  key: const Key('order-customer-clear'),
                  tooltip: 'No customer',
                  icon: const Icon(Icons.clear),
                  onPressed: onClear,
                )
              : const Icon(Icons.search),
          border: const OutlineInputBorder(),
        ),
        child: Text(
          customer == null ? 'Choose a customer' : '${customer!.name} (No. ${customer!.number})',
        ),
      ),
    );
  }
}
