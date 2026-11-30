import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../api/api_client.dart';
import 'tables_api.dart';

/// Admin: the restaurant's tables, which waiters pick when taking an order,
/// and the groups (rows or areas) that sort them into tabs on the order screen.
/// Sent orders keep their table number as text, so editing or deleting a
/// table or group never changes them.
class TablesScreen extends StatefulWidget {
  const TablesScreen({super.key, required this.api});

  final TablesApi api;

  @override
  State<TablesScreen> createState() => _TablesScreenState();
}

class _TablesScreenState extends State<TablesScreen> {
  List<TableData>? _tables;
  List<TableGroupData> _groups = const [];
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final tables = await widget.api.list();
      final groups = await widget.api.adminGroups();
      if (mounted) {
        setState(() {
          _tables = tables;
          _groups = groups;
          _error = null;
        });
      }
    } on ApiError catch (e) {
      if (mounted) setState(() => _error = e.message);
    }
  }

  Future<void> _openForm([TableData? table]) async {
    final saved = await showDialog<bool>(
      context: context,
      builder: (_) => _TableFormDialog(api: widget.api, table: table, groups: _groups),
    );
    if (saved == true) await _load();
  }

  Future<void> _openGroupForm([TableGroupData? group]) async {
    final saved = await showDialog<bool>(
      context: context,
      builder: (_) => _GroupFormDialog(api: widget.api, group: group),
    );
    if (saved == true) await _load();
  }

  /// Moves [group] one place up ([delta] -1) or down (+1).
  Future<void> _moveGroup(TableGroupData group, int delta) async {
    final ids = [for (final g in _groups) g.id];
    final from = ids.indexOf(group.id);
    final to = from + delta;
    if (to < 0 || to >= ids.length) return;
    ids
      ..removeAt(from)
      ..insert(to, group.id);
    await _run(() => widget.api.reorderGroups(ids));
  }

  Future<void> _deleteGroup(TableGroupData group) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text('Delete group ${group.name}?'),
        content: const Text('Its tables are kept without a group.'),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(context, false),
              child: const Text('Cancel')),
          FilledButton(
              key: const Key('group-delete-confirm'),
              onPressed: () => Navigator.pop(context, true),
              child: const Text('Delete')),
        ],
      ),
    );
    if (confirmed != true) return;
    await _run(() => widget.api.deleteGroup(group.id));
  }

  /// Runs an admin change, shows its error, and reloads.
  Future<void> _run(Future<void> Function() change) async {
    try {
      await change();
    } on ApiError catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
    await _load();
  }

  String? _groupName(int? id) {
    for (final g in _groups) {
      if (g.id == id) return g.name;
    }
    return null;
  }

  Future<void> _delete(TableData table) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text('Delete table ${table.number}?'),
        content: const Text('Orders already sent keep their table number.'),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(context, false),
              child: const Text('Cancel')),
          FilledButton(
              key: const Key('table-delete-confirm'),
              onPressed: () => Navigator.pop(context, true),
              child: const Text('Delete')),
        ],
      ),
    );
    if (confirmed != true) return;
    await _run(() => widget.api.delete(table.id));
  }

  List<Widget> _groupSection(BuildContext context) => [
        ListTile(
          title: Text('Groups', style: Theme.of(context).textTheme.titleMedium),
          subtitle: const Text('Rows or areas; waiters pick tables by group'),
          trailing: TextButton.icon(
            key: const Key('group-add'),
            onPressed: () => _openGroupForm(),
            icon: const Icon(Icons.add),
            label: const Text('Add group'),
          ),
        ),
        for (final (i, g) in _groups.indexed)
          ListTile(
            key: Key('group-${g.id}'),
            leading: const Icon(Icons.folder_outlined),
            title: Text(g.name),
            onTap: () => _openGroupForm(g),
            trailing: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                IconButton(
                  key: Key('group-up-${g.id}'),
                  tooltip: 'Move up',
                  icon: const Icon(Icons.arrow_upward),
                  onPressed: i == 0 ? null : () => _moveGroup(g, -1),
                ),
                IconButton(
                  key: Key('group-down-${g.id}'),
                  tooltip: 'Move down',
                  icon: const Icon(Icons.arrow_downward),
                  onPressed: i == _groups.length - 1 ? null : () => _moveGroup(g, 1),
                ),
                IconButton(
                  key: Key('group-delete-${g.id}'),
                  tooltip: 'Delete',
                  icon: const Icon(Icons.delete_outline),
                  onPressed: () => _deleteGroup(g),
                ),
              ],
            ),
          ),
        const Divider(),
      ];

  /// The table's group and whether it is inactive, e.g. "Row 1 · inactive".
  Widget? _tableSubtitle(TableData t) {
    final parts = [?_groupName(t.groupId), if (!t.active) 'inactive'];
    return parts.isEmpty ? null : Text(parts.join(' · '), key: Key('table-subtitle-${t.number}'));
  }

  @override
  Widget build(BuildContext context) {
    final tables = _tables;
    return Scaffold(
      floatingActionButton: FloatingActionButton.extended(
        key: const Key('table-add'),
        onPressed: () => _openForm(),
        icon: const Icon(Icons.add),
        label: const Text('Add table'),
      ),
      body: _error != null
          ? Center(child: Text(_error!))
          : tables == null
              ? const Center(child: CircularProgressIndicator())
              : ListView(
                      padding: const EdgeInsets.only(bottom: 88),
                      children: [
                        ..._groupSection(context),
                        if (tables.isEmpty)
                          const Padding(
                            padding: EdgeInsets.all(24),
                            child: Center(
                                child: Text(
                                    'No tables yet. Waiters type the table by hand until you add some.')),
                          ),
                        for (final t in tables)
                          ListTile(
                            key: Key('table-${t.number}'),
                            leading: CircleAvatar(child: Text(t.number, maxLines: 1)),
                            title: Text(t.name ?? 'Table ${t.number}',
                                style: t.active
                                    ? null
                                    : const TextStyle(
                                        decoration: TextDecoration.lineThrough)),
                            subtitle: _tableSubtitle(t),
                            onTap: () => _openForm(t),
                            trailing: IconButton(
                              key: Key('table-delete-${t.number}'),
                              tooltip: 'Delete',
                              icon: const Icon(Icons.delete_outline),
                              onPressed: () => _delete(t),
                            ),
                          ),
                      ],
                    ),
    );
  }
}

class _TableFormDialog extends StatefulWidget {
  const _TableFormDialog({required this.api, this.table, required this.groups});

  final TablesApi api;
  final TableData? table;
  final List<TableGroupData> groups;

  @override
  State<_TableFormDialog> createState() => _TableFormDialogState();
}

class _TableFormDialogState extends State<_TableFormDialog> {
  late final _number = TextEditingController(text: widget.table?.number);
  late final _name = TextEditingController(text: widget.table?.name);
  late bool _active = widget.table?.active ?? true;
  late int? _groupId = widget.table?.groupId;
  Map<String, String> _fieldErrors = {};
  String? _error;
  bool _busy = false;

  bool get _isNew => widget.table == null;

  Future<void> _save() async {
    setState(() {
      _busy = true;
      _error = null;
      _fieldErrors = {};
    });
    final number = _number.text.trim();
    final name = _name.text.trim().isEmpty ? null : _name.text.trim();
    try {
      if (_isNew) {
        await widget.api.create(number: number, name: name, groupId: _groupId);
      } else {
        await widget.api.update(widget.table!.id,
            number: number, name: name, active: _active, groupId: _groupId);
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
      title: Text(_isNew ? 'Add table' : 'Edit table ${widget.table!.number}'),
      content: SizedBox(
        width: 360,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(
              key: const Key('table-number'),
              controller: _number,
              autofocus: true,
              textCapitalization: TextCapitalization.characters,
              inputFormatters: [LengthLimitingTextInputFormatter(10)],
              decoration: InputDecoration(
                  labelText: 'Number',
                  helperText: 'Shown on orders and tickets',
                  errorText: _fieldErrors['number']),
            ),
            TextField(
              key: const Key('table-name'),
              controller: _name,
              inputFormatters: [LengthLimitingTextInputFormatter(60)],
              decoration: InputDecoration(
                  labelText: 'Name (optional)',
                  hintText: 'e.g. Terrace window',
                  errorText: _fieldErrors['name']),
            ),
            if (widget.groups.isNotEmpty)
              DropdownButtonFormField<int?>(
                key: const Key('table-group'),
                initialValue: _groupId,
                decoration: InputDecoration(
                    labelText: 'Group', errorText: _fieldErrors['groupId']),
                items: [
                  const DropdownMenuItem(value: null, child: Text('No group')),
                  for (final g in widget.groups)
                    DropdownMenuItem(value: g.id, child: Text(g.name)),
                ],
                onChanged: (v) => setState(() => _groupId = v),
              ),
            if (!_isNew)
              SwitchListTile(
                key: const Key('table-active'),
                title: const Text('Active'),
                subtitle: const Text('Inactive tables are hidden from waiters'),
                value: _active,
                onChanged: (v) => setState(() => _active = v),
              ),
            if (_error != null) ...[
              const SizedBox(height: 8),
              Text(_error!,
                  style: TextStyle(color: Theme.of(context).colorScheme.error)),
            ],
          ],
        ),
      ),
      actions: [
        TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Cancel')),
        FilledButton(
            key: const Key('table-save'),
            onPressed: _busy ? null : _save,
            child: const Text('Save')),
      ],
    );
  }
}

class _GroupFormDialog extends StatefulWidget {
  const _GroupFormDialog({required this.api, this.group});

  final TablesApi api;
  final TableGroupData? group;

  @override
  State<_GroupFormDialog> createState() => _GroupFormDialogState();
}

class _GroupFormDialogState extends State<_GroupFormDialog> {
  late final _name = TextEditingController(text: widget.group?.name);
  Map<String, String> _fieldErrors = {};
  String? _error;
  bool _busy = false;

  bool get _isNew => widget.group == null;

  Future<void> _save() async {
    setState(() {
      _busy = true;
      _error = null;
      _fieldErrors = {};
    });
    final name = _name.text.trim();
    try {
      if (_isNew) {
        await widget.api.createGroup(name);
      } else {
        await widget.api.renameGroup(widget.group!.id, name);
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
      title: Text(_isNew ? 'Add group' : 'Rename group ${widget.group!.name}'),
      content: SizedBox(
        width: 360,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(
              key: const Key('group-name'),
              controller: _name,
              autofocus: true,
              inputFormatters: [LengthLimitingTextInputFormatter(60)],
              decoration: InputDecoration(
                  labelText: 'Name',
                  hintText: 'e.g. Row 1 or Terrace',
                  errorText: _fieldErrors['name']),
              onSubmitted: (_) => _busy ? null : _save(),
            ),
            if (_error != null) ...[
              const SizedBox(height: 8),
              Text(_error!,
                  style: TextStyle(color: Theme.of(context).colorScheme.error)),
            ],
          ],
        ),
      ),
      actions: [
        TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Cancel')),
        FilledButton(
            key: const Key('group-save'),
            onPressed: _busy ? null : _save,
            child: const Text('Save')),
      ],
    );
  }
}
