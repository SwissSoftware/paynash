import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../api/api_client.dart';
import '../orders/order_history_screen.dart' show formatTime;
import 'printers_api.dart';

/// Admin: the printers, with a test print. Each printer prints the lines of
/// the categories assigned to it and/or invoice receipts; a category may go to
/// several printers, and categories without a printer are not printed
/// (change printer-category-routing).
class PrintersScreen extends StatefulWidget {
  const PrintersScreen({super.key, required this.api, this.receipts = true, this.openUrl});

  final PrintersApi api;

  /// Opens a printer's web configuration; the system browser by default.
  final Future<bool> Function(Uri url)? openUrl;

  /// Whether the "receipts" switch is shown (feature `invoices`, spec
  /// ticket-printing "Printers and category routing"). Hiding it keeps the
  /// printer's stored setting.
  final bool receipts;

  @override
  State<PrintersScreen> createState() => _PrintersScreenState();
}

class _PrintersScreenState extends State<PrintersScreen> {
  List<PrinterData>? _printers;
  List<PrinterCategory> _unprinted = const [];
  bool _direct = true;
  String? _error;
  int? _testing;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final list = await widget.api.list();
      if (mounted) {
        setState(() {
          _printers = list.printers;
          _unprinted = list.unprintedCategories;
          _direct = list.directPrinting;
          _error = null;
        });
      }
    } on ApiError catch (e) {
      if (mounted) setState(() => _error = e.message);
    }
  }

  Future<void> _openForm([PrinterData? printer, String? address]) async {
    final saved = await showDialog<bool>(
      context: context,
      builder: (_) => _PrinterFormDialog(
        api: widget.api,
        printer: printer,
        receipts: widget.receipts,
        address: address,
      ),
    );
    if (saved == true) await _load();
  }

  /// Searches the network for printers; "Add" on a found printer opens the
  /// printer form with its address (change add-printer-discovery).
  Future<void> _search() async {
    final address = await showDialog<String>(
      context: context,
      builder: (_) => _SearchDialog(
        api: widget.api,
        openUrl: widget.openUrl ?? (url) => launchUrl(url, webOnlyWindowName: '_blank'),
      ),
    );
    if (address != null && mounted) await _openForm(null, address);
  }

  Future<void> _test(PrinterData printer) async {
    setState(() => _testing = printer.id);
    String message;
    try {
      final error = await widget.api.testPrint(printer.id);
      message = error == null
          ? 'Test print sent to ${printer.name}'
          : 'Test print on ${printer.name} failed: $error';
    } on ApiError catch (e) {
      message = e.message;
    } finally {
      if (mounted) setState(() => _testing = null);
    }
    if (mounted) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
    }
  }

  @override
  Widget build(BuildContext context) {
    final printers = _printers;
    return Scaffold(
      floatingActionButton: FloatingActionButton.extended(
        key: const Key('printer-add'),
        onPressed: () => _openForm(),
        icon: const Icon(Icons.add),
        label: const Text('Add printer'),
      ),
      body: _error != null
          ? Center(child: Text(_error!))
          : printers == null
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.only(bottom: 88),
              children: [
                if (_direct)
                  Padding(
                    padding: const EdgeInsets.fromLTRB(8, 8, 8, 0),
                    child: Align(
                      alignment: Alignment.centerLeft,
                      child: TextButton.icon(
                        key: const Key('printer-search'),
                        onPressed: _search,
                        icon: const Icon(Icons.wifi_find),
                        label: const Text('Find printers in the network'),
                      ),
                    ),
                  )
                else
                  const ListTile(
                    key: Key('printer-needs-device'),
                    leading: Icon(Icons.info_outline),
                    title: Text('Printing needs a device in the restaurant'),
                    subtitle: Text(
                      'This installation runs in the cloud and cannot reach the printers itself. '
                      'Tickets wait until a device in the restaurant prints them.',
                    ),
                  ),
                if (_unprinted.isNotEmpty)
                  ListTile(
                    key: const Key('printer-unprinted'),
                    leading: const Icon(Icons.info_outline),
                    title: Text('Not printed: ${_unprinted.map((c) => c.name).join(', ')}'),
                    subtitle: const Text(
                      'No active printer prints these categories. Assign them to a printer '
                      'if their tickets are needed.',
                    ),
                  ),
                for (final p in printers)
                  ListTile(
                    key: Key('printer-${p.name}'),
                    leading: Icon(
                      p.printsReceipts && !p.printsTickets
                          ? Icons.receipt_long
                          : Icons.print_outlined,
                    ),
                    title: Text(
                      p.name,
                      style: p.active
                          ? null
                          : const TextStyle(decoration: TextDecoration.lineThrough),
                    ),
                    subtitle: Text(
                      [
                        '${p.address} · ${p.deviceId}${p.active ? '' : ' · inactive'}',
                        _prints(p),
                        if (p.active && _direct) 'Status: ${p.status}',
                        for (final s in p.stations)
                          '${s.name}: ${s.lastSeenAt == null ? 'never connected' : 'last seen ${formatTime(s.lastSeenAt!)}'}',
                      ].join('\n'),
                      key: Key('printer-info-${p.name}'),
                      style: p.active && p.status != 'ready' && p.status != 'unknown'
                          ? TextStyle(color: Theme.of(context).colorScheme.error)
                          : null,
                    ),
                    isThreeLine: true,
                    onTap: () => _openForm(p),
                    trailing: !_direct
                        ? null
                        : TextButton.icon(
                            key: Key('printer-test-${p.name}'),
                            onPressed: _testing == null ? () => _test(p) : null,
                            icon: _testing == p.id
                                ? const SizedBox.square(
                                    dimension: 16,
                                    child: CircularProgressIndicator(strokeWidth: 2),
                                  )
                                : const Icon(Icons.print),
                            label: const Text('Test print'),
                          ),
                  ),
              ],
            ),
    );
  }
}

/// "Tickets: Pizza, Dessert · Receipts", or "Prints nothing".
String _prints(PrinterData p) {
  final parts = [
    if (p.printsTickets)
      'Tickets: ${p.categories.isEmpty ? 'no categories' : p.categories.map((c) => c.name).join(', ')}',
    if (p.printsReceipts) 'Receipts',
  ];
  return parts.isEmpty ? 'Prints nothing' : parts.join(' · ');
}

class _PrinterFormDialog extends StatefulWidget {
  const _PrinterFormDialog({required this.api, this.printer, required this.receipts, this.address});

  final bool receipts;

  /// The address of a new printer found by the search.
  final String? address;

  final PrintersApi api;
  final PrinterData? printer;

  @override
  State<_PrinterFormDialog> createState() => _PrinterFormDialogState();
}

class _PrinterFormDialogState extends State<_PrinterFormDialog> {
  late final _name = TextEditingController(text: widget.printer?.name);
  late final _address = TextEditingController(text: widget.printer?.address ?? widget.address);
  late final _deviceId = TextEditingController(text: widget.printer?.deviceId ?? 'local_printer');
  late bool _printsTickets = widget.printer?.printsTickets ?? true;
  late bool _printsReceipts = widget.printer?.printsReceipts ?? false;
  late final Set<int> _categoryIds = {for (final c in widget.printer?.categories ?? const []) c.id};
  late bool _active = widget.printer?.active ?? true;
  List<PrinterCategory>? _categories;
  Map<String, String> _fieldErrors = {};
  String? _error;
  bool _busy = false;

  bool get _isNew => widget.printer == null;

  @override
  void initState() {
    super.initState();
    _loadCategories();
  }

  Future<void> _loadCategories() async {
    try {
      final categories = await widget.api.categories();
      if (mounted) setState(() => _categories = categories);
    } on ApiError catch (e) {
      if (mounted) setState(() => _error = e.message);
    }
  }

  /// The server refused to delete the printer because it has open tickets;
  /// offers to deactivate it instead (change delete-printers, design D5).
  bool _deleteBlocked = false;

  Future<void> _delete() async {
    final printer = widget.printer!;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text('Delete ${printer.name}?'),
        content: const Text(
          'Tickets it already printed keep its name. Its categories are no longer printed '
          'unless another printer has them.',
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Cancel')),
          FilledButton(
            key: const Key('printer-delete-confirm'),
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Delete'),
          ),
        ],
      ),
    );
    if (confirmed != true || !mounted) return;
    setState(() {
      _busy = true;
      _error = null;
      _deleteBlocked = false;
    });
    try {
      await widget.api.delete(printer.id);
      if (mounted) Navigator.pop(context, true);
    } on ApiError catch (e) {
      if (mounted) {
        setState(() {
          _error = e.message;
          _deleteBlocked = e.status == 409;
        });
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _deactivateInstead() async {
    setState(() => _active = false);
    await _save();
  }

  Future<void> _save() async {
    setState(() {
      _busy = true;
      _error = null;
      _deleteBlocked = false;
      _fieldErrors = {};
    });
    try {
      if (_isNew) {
        await widget.api.create(
          name: _name.text.trim(),
          address: _address.text.trim(),
          deviceId: _deviceId.text.trim(),
          printsTickets: _printsTickets,
          printsReceipts: _printsReceipts,
          categoryIds: _categoryIds.toList(),
          active: _active,
        );
      } else {
        await widget.api.update(
          widget.printer!.id,
          name: _name.text.trim(),
          address: _address.text.trim(),
          deviceId: _deviceId.text.trim(),
          printsTickets: _printsTickets,
          printsReceipts: _printsReceipts,
          categoryIds: _categoryIds.toList(),
          active: _active,
        );
      }
      if (mounted) Navigator.pop(context, true);
    } on ApiError catch (e) {
      if (mounted) {
        setState(() {
          _fieldErrors = e.fieldErrors;
          _error = e.fieldErrors.isEmpty ? e.message : null;
        });
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(_isNew ? 'Add printer' : 'Edit ${widget.printer!.name}'),
      content: SizedBox(
        width: 420,
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(
                key: const Key('printer-name'),
                controller: _name,
                decoration: InputDecoration(
                  labelText: 'Name',
                  hintText: 'e.g. Kitchen',
                  errorText: _fieldErrors['name'],
                ),
              ),
              TextField(
                key: const Key('printer-address'),
                controller: _address,
                decoration: InputDecoration(
                  labelText: 'Address',
                  hintText: 'e.g. 192.168.1.50',
                  errorText: _fieldErrors['address'],
                ),
              ),
              TextField(
                key: const Key('printer-device-id'),
                controller: _deviceId,
                decoration: InputDecoration(
                  labelText: 'ePOS device ID',
                  errorText: _fieldErrors['deviceId'],
                ),
              ),
              const SizedBox(height: 8),
              SwitchListTile(
                key: const Key('printer-tickets'),
                title: const Text('Tickets'),
                subtitle: const Text('Prints the lines of the selected categories'),
                value: _printsTickets,
                onChanged: (v) => setState(() => _printsTickets = v),
              ),
              if (_printsTickets) _categoryChips(context),
              if (_fieldErrors['categoryIds'] != null)
                Padding(
                  padding: const EdgeInsets.only(top: 8),
                  child: Text(
                    _fieldErrors['categoryIds']!,
                    key: const Key('printer-categories-error'),
                    style: TextStyle(color: Theme.of(context).colorScheme.error),
                  ),
                ),
              if (widget.receipts)
                SwitchListTile(
                  key: const Key('printer-receipts'),
                  title: const Text('Receipts'),
                  subtitle: const Text('Prints invoice receipts'),
                  value: _printsReceipts,
                  onChanged: (v) => setState(() => _printsReceipts = v),
                ),
              SwitchListTile(
                key: const Key('printer-active'),
                title: const Text('Active'),
                value: _active,
                onChanged: (v) => setState(() => _active = v),
              ),
              if (_error != null)
                Text(
                  _error!,
                  key: const Key('printer-error'),
                  style: TextStyle(color: Theme.of(context).colorScheme.error),
                ),
              if (_deleteBlocked && _active)
                Align(
                  alignment: Alignment.centerLeft,
                  child: TextButton(
                    key: const Key('printer-delete-deactivate'),
                    onPressed: _busy ? null : _deactivateInstead,
                    child: const Text('Deactivate instead'),
                  ),
                ),
            ],
          ),
        ),
      ),
      actions: [
        if (!_isNew)
          TextButton(
            key: const Key('printer-delete'),
            onPressed: _busy ? null : _delete,
            style: TextButton.styleFrom(foregroundColor: Theme.of(context).colorScheme.error),
            child: const Text('Delete'),
          ),
        TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Cancel')),
        FilledButton(
          key: const Key('printer-save'),
          onPressed: _busy ? null : _save,
          child: const Text('Save'),
        ),
      ],
    );
  }

  Widget _categoryChips(BuildContext context) {
    final categories = _categories;
    if (categories == null) return const LinearProgressIndicator();
    if (categories.isEmpty) {
      return const Padding(
        padding: EdgeInsets.symmetric(horizontal: 16),
        child: Text('No categories yet. Create them in the menu first.'),
      );
    }
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16),
      child: Wrap(
        key: const Key('printer-categories'),
        spacing: 8,
        runSpacing: 4,
        children: [
          for (final c in categories)
            FilterChip(
              key: Key('printer-category-${c.name}'),
              label: Text(c.name),
              selected: _categoryIds.contains(c.id),
              onSelected: (on) =>
                  setState(() => on ? _categoryIds.add(c.id) : _categoryIds.remove(c.id)),
            ),
        ],
      ),
    );
  }
}

/// Searches the network of this device (or another one entered) for Epson
/// printers and lists them; pops with the address of a printer to add.
class _SearchDialog extends StatefulWidget {
  const _SearchDialog({required this.api, required this.openUrl});

  final PrintersApi api;
  final Future<bool> Function(Uri url) openUrl;

  @override
  State<_SearchDialog> createState() => _SearchDialogState();
}

class _SearchDialogState extends State<_SearchDialog> {
  final _network = TextEditingController();
  PrinterSearch? _result;
  String? _networkError;
  String? _error;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _search();
  }

  @override
  void dispose() {
    _network.dispose();
    super.dispose();
  }

  Future<void> _search() async {
    setState(() {
      _busy = true;
      _networkError = null;
      _error = null;
    });
    try {
      final result = await widget.api.discover(network: _network.text);
      if (mounted) setState(() => _result = result);
    } on ApiError catch (e) {
      if (mounted) {
        setState(() {
          _result = null;
          _networkError = e.fieldErrors['network'];
          _error = _networkError == null ? e.message : null;
        });
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Widget _row(FoundPrinter p) {
    final Widget? action;
    final String status;
    if (p.configured) {
      status = 'Added as ${p.configuredName}';
      action = null;
    } else if (p.ready) {
      status = 'ePOS-Print ready';
      action = FilledButton.tonal(
        key: Key('printer-found-add-${p.address}'),
        onPressed: () => Navigator.pop(context, p.address),
        child: const Text('Add'),
      );
    } else {
      status = 'Epson printer, ePOS-Print off: enable it in its web configuration, then search again';
      action = TextButton(
        key: Key('printer-found-setup-${p.address}'),
        onPressed: () => widget.openUrl(Uri.parse('http://${p.address}/')),
        child: const Text('Open setup'),
      );
    }
    return ListTile(
      key: Key('printer-found-${p.address}'),
      contentPadding: EdgeInsets.zero,
      leading: Icon(p.ready ? Icons.print_outlined : Icons.print_disabled_outlined),
      title: Text(p.address),
      subtitle: Text([status, ?p.hint].join('\n')),
      trailing: action,
    );
  }

  @override
  Widget build(BuildContext context) {
    final result = _result;
    return AlertDialog(
      title: const Text('Find printers'),
      content: SizedBox(
        width: 480,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Expanded(
                  child: TextField(
                    key: const Key('printer-search-network'),
                    controller: _network,
                    keyboardType: TextInputType.number,
                    decoration: InputDecoration(
                      labelText: 'Network',
                      hintText: 'This device\'s network, or e.g. 192.168.1',
                      errorText: _networkError,
                      errorMaxLines: 3,
                    ),
                    onSubmitted: (_) => _busy ? null : _search(),
                  ),
                ),
                const SizedBox(width: 8),
                Padding(
                  padding: const EdgeInsets.only(top: 8),
                  child: FilledButton(
                    key: const Key('printer-search-start'),
                    onPressed: _busy ? null : _search,
                    child: const Text('Search'),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 16),
            if (_busy)
              const Row(
                children: [
                  SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2)),
                  SizedBox(width: 12),
                  Text('Searching… nothing is printed'),
                ],
              )
            else if (_error != null)
              Text(_error!, style: TextStyle(color: Theme.of(context).colorScheme.error))
            else if (result != null) ...[
              Text(
                'Searched ${result.network}.x in ${(result.durationMs / 1000).toStringAsFixed(1)} s',
                key: const Key('printer-search-summary'),
                style: Theme.of(context).textTheme.bodySmall,
              ),
              if (result.printers.isEmpty)
                Padding(
                  padding: const EdgeInsets.only(top: 12),
                  child: Text(
                    'No Epson printers found in ${result.network}.x.',
                    key: const Key('printer-search-empty'),
                  ),
                )
              else
                Flexible(
                  child: ListView(
                    shrinkWrap: true,
                    children: [for (final p in result.printers) _row(p)],
                  ),
                ),
              const SizedBox(height: 12),
              Text(
                'Reserve a fixed IP for each printer in the router, so its address does not change.',
                style: Theme.of(context).textTheme.bodySmall,
              ),
            ],
          ],
        ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(context), child: const Text('Close')),
      ],
    );
  }
}
