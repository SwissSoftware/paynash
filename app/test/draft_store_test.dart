import 'package:flutter_test/flutter_test.dart';
import 'package:paynesh_pos/customers/customer_models.dart';
import 'package:paynesh_pos/menu/menu_models.dart';
import 'package:paynesh_pos/orders/draft_store.dart';
import 'package:paynesh_pos/orders/order_models.dart';

final cola = MenuItemData(id: 1, name: 'Cola', price: '4.50');
final beer = MenuItemData(id: 2, name: 'Beer', price: '6.00');
final laura = CustomerData(id: 7, number: 1, name: 'Laura Meier');

void add(DraftStore store, MenuItemData item, {int qty = 1}) {
  store.current.lines.add(DraftLine(item, qty: qty));
  store.current.sendKey = null;
  store.changed();
}

List<String> names(OrderDraft? draft) => [for (final l in draft!.lines) l.item.name];

void main() {
  test('switching keeps each table its own draft', () {
    final store = DraftStore();
    store.switchTo('3');
    add(store, cola);
    add(store, beer);

    store.switchTo('5');
    expect(store.currentKey, '5');
    expect(store.current.lines, isEmpty);

    store.switchTo('3');
    expect(names(store.current), ['Cola', 'Beer']);
  });

  test('labels are matched upper-cased and trimmed', () {
    final store = DraftStore()..switchTo(' t12 ');
    add(store, cola);
    expect(store.currentKey, 'T12');
    expect(store.draftOf('t12'), same(store.current));
  });

  test('take along appends the lines as separate lines and clears the source', () {
    final store = DraftStore()..switchTo('5');
    add(store, cola);
    store.current.sendKey = 'old';
    store.switchTo('3');
    add(store, beer);
    store.current.customer = laura;

    store.takeAlongTo('5');

    expect(store.currentKey, '5');
    expect(names(store.current), ['Cola', 'Beer']);
    expect(store.current.customer, same(laura));
    expect(store.current.sendKey, isNull, reason: 'a changed draft needs a new key');
    expect(store.draftOf('3'), isNull);
    expect(store.openTables, {'5': 2});
  });

  test('take along keeps the customer of the target', () {
    final other = CustomerData(id: 8, number: 2, name: 'Sara Keller');
    final store = DraftStore()..switchTo('5');
    add(store, cola);
    store.current.customer = other;
    store.switchTo('3');
    add(store, beer);
    store.current.customer = laura;

    store.takeAlongTo('5');
    expect(store.current.customer, same(other));
  });

  test('lines without a table are taken along to the chosen table', () {
    final store = DraftStore();
    add(store, cola, qty: 2);
    store.takeAlongTo('5');
    expect(store.currentKey, '5');
    expect(store.openTables, {'5': 2});
  });

  test('leave keeps the lines at the previous table', () {
    final store = DraftStore()..switchTo('3');
    add(store, cola);
    add(store, beer);
    store.switchTo('5');
    add(store, cola);

    expect(store.openTables, {'3': 2, '5': 1});
  });

  test('clearing after send removes only the sent draft', () {
    final store = DraftStore()..switchTo('3');
    add(store, beer);
    store.switchTo('7');
    add(store, cola);
    final sent = store.current;

    store.clearSent(sent);

    expect(store.currentKey, isNull);
    expect(store.current.lines, isEmpty);
    expect(store.openTables, {'3': 1});
  });

  test('empty drafts are dropped', () {
    final store = DraftStore()..switchTo('3');
    add(store, cola);
    store.current.lines.clear();
    store.changed();
    store.switchTo('5');

    expect(store.openTables, isEmpty);
    expect(store.draftOf('3'), isNull);
  });

  test('the chosen draft keeps its customer without lines', () {
    final store = DraftStore();
    store.current.customer = laura;
    store.changed();
    expect(store.current.customer, same(laura));
  });

  test('expanded starts false and notifies', () {
    final store = DraftStore();
    var notified = 0;
    store.addListener(() => notified++);
    expect(store.expanded, isFalse);
    store.expanded = true;
    expect(store.expanded, isTrue);
    expect(notified, 1);
  });
}
