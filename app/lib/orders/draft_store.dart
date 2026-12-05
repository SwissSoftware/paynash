import 'package:flutter/foundation.dart';

import '../customers/customer_models.dart';
import 'order_models.dart';

/// An order being built on this device for one table (or for no table).
class OrderDraft {
  final lines = <DraftLine>[];

  /// The order's customer, while customers are on.
  CustomerData? customer;

  /// Kept while the draft is unchanged, so retrying a send whose answer was
  /// lost cannot create a second order.
  String? sendKey;

  bool get isEmpty => lines.isEmpty;

  int get itemCount => lines.fold(0, (sum, l) => sum + l.qty);
}

/// The open orders of one login session, kept per table in memory (change
/// open-orders-per-table, design D1). Owned by the home shell, so it is
/// discarded on logout and when the app closes.
class DraftStore extends ChangeNotifier {
  final _drafts = <String?, OrderDraft>{};
  String? _current;
  bool _expanded = false;

  static String? keyOf(String? label) {
    final key = label?.trim().toUpperCase();
    return key == null || key.isEmpty ? null : key;
  }

  /// The chosen table label (upper-cased), or null for none.
  String? get currentKey => _current;

  /// The draft of the chosen table. It is only kept in the store once it has
  /// lines or a customer; see [tidy].
  OrderDraft get current => _drafts.putIfAbsent(_current, OrderDraft.new);

  /// Phone layout: whether the order lines are shown (design D5).
  bool get expanded => _expanded;
  set expanded(bool value) {
    if (value == _expanded) return;
    _expanded = value;
    notifyListeners();
  }

  /// The draft for [label], if one with lines exists.
  OrderDraft? draftOf(String? label) {
    final draft = _drafts[keyOf(label)];
    return draft == null || draft.isEmpty ? null : draft;
  }

  /// Table labels with an open order (lines), and their item counts.
  Map<String, int> get openTables => {
    for (final MapEntry(:key, :value) in _drafts.entries)
      if (key != null && !value.isEmpty) key: value.itemCount,
  };

  /// Call after changing [current] in place.
  void changed() {
    tidy();
    notifyListeners();
  }

  /// Chooses [label] and shows its draft; the current draft stays at its
  /// table ("leave").
  void switchTo(String? label) {
    _current = keyOf(label);
    changed();
  }

  /// Chooses [label] and appends the current draft's lines to its draft as
  /// separate lines; the customer moves along if the target has none
  /// ("take along", design D2). The previous draft is removed.
  void takeAlongTo(String? label) {
    final target = keyOf(label);
    if (target == _current) return;
    final source = _drafts.remove(_current);
    _current = target;
    if (source != null) {
      final draft = current;
      draft.lines.addAll(source.lines);
      draft.customer ??= source.customer;
      if (source.lines.isNotEmpty || source.customer != null) draft.sendKey = null;
    }
    changed();
  }

  /// After a successful send: removes [sent] and chooses no table (design D3).
  void clearSent(OrderDraft sent) {
    _drafts.removeWhere((_, d) => identical(d, sent));
    _current = null;
    changed();
  }

  /// Drops drafts without lines, except the chosen one while it holds a
  /// customer, so "open order" means "has lines".
  void tidy() {
    _drafts.removeWhere((key, d) => d.isEmpty && !(key == _current && d.customer != null));
  }
}
