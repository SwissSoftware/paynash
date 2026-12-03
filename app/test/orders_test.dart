import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:paynesh_pos/orders/order_screen.dart';
import 'package:paynesh_pos/orders/polling.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'support/app_harness.dart';
import 'support/fake_backend.dart';
import 'support/table_picker.dart';

class _Menu {
  late int drinks, cola, beer, pizza;
}

/// Logs in as Anna (or as an admin) on the New order tab, with Cola, Beer, and
/// Margherita on the menu.
Future<(AppHarness, _Menu)> start(
  WidgetTester tester, {
  Size size = const Size(1280, 900),
  bool admin = false,
  void Function(FakeBackend backend)? setup,
}) async {
  final app = AppHarness(tester);
  final menu = _Menu();
  final b = app.backend;
  b.addStaff('anna', 'waiter', '4711', displayName: 'Anna');
  b.addStaff('boss', 'admin', '1111', displayName: 'Boss');
  setup?.call(b);
  menu.drinks = b.addCategory('Drinks');
  menu.cola = b.addItem(menu.drinks, 'Cola', '4.50');
  menu.beer = b.addItem(menu.drinks, 'Beer', '6.00');
  menu.pizza = b.addItem(b.addCategory('Pizzas'), 'Margherita', '18.00');
  await app.start();
  if (size != const Size(1280, 900)) tester.view.physicalSize = size;
  await app.login(admin ? 'boss' : 'anna', admin ? '1111' : '4711');
  return (app, menu);
}

Future<void> tapTile(WidgetTester tester, int itemId) async {
  await closePicker(tester);
  await tester.tap(find.byKey(Key('menu-tile-$itemId')));
  await tester.pumpAndSettle();
}

Future<void> send(WidgetTester tester) async {
  await closePicker(tester);
  await tester.tap(sendButton());
  await tester.pumpAndSettle();
}

Future<void> openHistory(WidgetTester tester) async {
  await tester.tap(find.text('History'));
  await tester.pumpAndSettle();
}

Future<void> enterReason(WidgetTester tester, String reason) async {
  await tester.enterText(find.byKey(const Key('dialog-text')), reason);
  await tester.tap(find.byKey(const Key('dialog-submit')));
  await tester.pumpAndSettle();
}

/// Table groups for the order screen: "Row 1" (1, 2), "Row 2" (3, 4),
/// "Row 3" (31), "Terrace" (only the inactive T5), and the ungrouped T9.
class _Rows {
  late int row1, row2, row3, terrace;

  void addTo(FakeBackend b) {
    row1 = b.addTableGroup('Row 1');
    row2 = b.addTableGroup('Row 2');
    row3 = b.addTableGroup('Row 3');
    terrace = b.addTableGroup('Terrace');
    b
      ..addTable('1', groupId: row1)
      ..addTable('2', groupId: row1)
      ..addTable('3', groupId: row2)
      ..addTable('4', groupId: row2)
      ..addTable('31', groupId: row3)
      ..addTable('T5', groupId: terrace, active: false)
      ..addTable('T9');
  }
}

/// The user id of [username], for the favorite stored on the device.
int userId(AppHarness app, String username) =>
    app.backend.staff.firstWhere((s) => s.username == username).id;

/// Anna's stored favorite; Anna is always the first staff member added.
String annaFavoriteKey(FakeBackend b) =>
    'favoriteTableGroup.${b.staff.firstWhere((s) => s.username == 'anna').id}';

Finder groupTab(int? id) => find.byKey(Key(id == null ? 'table-group-all' : 'table-group-$id'));

bool tabSelected(WidgetTester tester, int? id) =>
    tester.widget<ChoiceChip>(groupTab(id)).selected;

Finder tableChip(String number) => find.byKey(Key('table-chip-$number'));

List<String> shownChips(WidgetTester tester) => [
  for (final e in find
      .byWidgetPredicate((w) => w is ChoiceChip && '${w.key}'.contains('table-chip-'))
      .evaluate())
    '${e.widget.key}'.replaceAll(RegExp(r"^\[<'table-chip-|'>\]$"), ''),
];

Future<int?> storedFavorite(AppHarness app, String username) async =>
    (await SharedPreferences.getInstance()).getInt('favoriteTableGroup.${userId(app, username)}');

/// Tabs are in the picker and scroll horizontally, so the picker is opened
/// and the tab scrolled into view first.
Future<void> selectTab(WidgetTester tester, int? id) async {
  await openPicker(tester);
  await tester.ensureVisible(groupTab(id));
  await tester.pumpAndSettle();
  await tester.tap(groupTab(id));
  await tester.pumpAndSettle();
}

/// Marks the group as favorite with a long press on its tab.
Future<void> favoriteTab(WidgetTester tester, int id) async {
  await openPicker(tester);
  await tester.ensureVisible(groupTab(id));
  await tester.pumpAndSettle();
  await tester.longPress(groupTab(id));
  await tester.pumpAndSettle();
}

Map<String, dynamic> lineOf(Map<String, dynamic> order, String name) =>
    (order['lines'] as List).cast<Map<String, dynamic>>().firstWhere((l) => l['name'] == name);

String total(WidgetTester tester) =>
    tester.widget<Text>(find.byKey(const Key('order-total'))).data!;

Finder sendButton() => find.byKey(const Key('order-send'));

bool sendEnabled(WidgetTester tester) => tester.widget<FilledButton>(sendButton()).enabled;

String sendLabel(WidgetTester tester) =>
    tester.widget<Text>(find.descendant(of: sendButton(), matching: find.byType(Text))).data!;

void main() {
  group('new order', () {
    testWidgets('tapping tiles builds the draft on the device with a running total', (
      tester,
    ) async {
      final (app, menu) = await start(tester);
      expect(sendEnabled(tester), isFalse);

      await tapTile(tester, menu.cola);
      await tapTile(tester, menu.cola);
      await tapTile(tester, menu.pizza);

      expect(tester.widget<Text>(find.byKey(const Key('line-qty-0'))).data, '2');
      expect(total(tester), 'CHF 27.00');
      expect(sendLabel(tester), 'Send (3)');
      expect(app.backend.orders, isEmpty, reason: 'nothing is stored before sending');
    });

    testWidgets('quantity and note can be changed and a line removed', (tester) async {
      final (_, menu) = await start(tester);
      await tapTile(tester, menu.pizza);

      await tester.tap(find.byKey(const Key('line-inc-0')));
      await tester.pump();
      await tester.tap(find.byKey(const Key('line-inc-0')));
      await tester.pump();
      await tester.tap(find.byKey(const Key('line-dec-0')));
      await tester.pump();
      expect(tester.widget<Text>(find.byKey(const Key('line-qty-0'))).data, '2');

      await tester.tap(find.byKey(const Key('line-note-0')));
      await tester.pumpAndSettle();
      await enterReason(tester, 'extra spicy');
      expect(find.text('extra spicy'), findsOneWidget);
      expect(total(tester), 'CHF 36.00');

      // A tile tap does not merge into a line with a note.
      await tapTile(tester, menu.pizza);
      expect(find.byKey(const Key('draft-line-1')), findsOneWidget);

      await tester.tap(find.byKey(const Key('line-remove-0')));
      await tester.pump();
      expect(find.text('extra spicy'), findsNothing);
      expect(total(tester), 'CHF 18.00');
    });

    testWidgets('sending saves the whole order and empties the screen', (tester) async {
      final (app, menu) = await start(tester);
      await enterTable(tester, 't12');
      await tapTile(tester, menu.cola);
      await tapTile(tester, menu.pizza);
      await tester.tap(find.byKey(const Key('line-note-1')));
      await tester.pumpAndSettle();
      await enterReason(tester, 'extra spicy');

      await send(tester);

      final order = app.backend.orders.single;
      expect(order['tableLabel'], 'T12');
      expect(order['status'], 'sent');
      expect(lineOf(order, 'Cola')['qty'], 1);
      expect(lineOf(order, 'Margherita')['note'], 'extra spicy');
      expect(find.text('Order for table T12 sent'), findsOneWidget);
      expect(find.byKey(const Key('draft-line-0')), findsNothing);
      expect(tableLineLabel(tester), 'Choose table');
      expect(pickerOpen(), isFalse);
      expect(total(tester), 'CHF 0.00');
    });

    testWidgets('a follow-up for the same table is a new order', (tester) async {
      final (app, menu) = await start(tester);
      await enterTable(tester, '12');
      await tapTile(tester, menu.cola);
      await send(tester);
      await enterTable(tester, '12');
      await tapTile(tester, menu.beer);
      await send(tester);

      expect(app.backend.orders, hasLength(2));
      expect((app.backend.orders.last['lines'] as List).single['name'], 'Beer');
    });

    testWidgets('the table is required and checked in the app', (tester) async {
      final (app, menu) = await start(tester);
      await tapTile(tester, menu.cola);

      await send(tester);
      expect(pickerOpen(), isTrue);
      expect(find.text('Choose a table'), findsWidgets);

      // An invalid label keeps the picker open with the error.
      await enterTable(tester, 'T-1');
      expect(pickerOpen(), isTrue);
      await send(tester);
      expect(pickerOpen(), isTrue);
      expect(find.text('1 to 10 letters or digits'), findsWidgets);
      expect(app.backend.orders, isEmpty);
      await closePicker(tester);
      expect(find.byKey(const Key('draft-line-0')), findsOneWidget);
    });

    testWidgets('a lost answer is retried with the same key and the order saved once', (
      tester,
    ) async {
      final (app, menu) = await start(tester);
      await enterTable(tester, '12');
      await tapTile(tester, menu.cola);
      app.backend.loseSendAnswers = 1;

      await send(tester);

      expect(find.text('Order for table 12 sent'), findsOneWidget);
      expect(app.backend.orders, hasLength(1));
      final keys = app.backend.orderWrites.map((w) => w.key).toList();
      expect(keys, hasLength(2));
      expect(keys.toSet(), hasLength(1));
      expect(
        keys.first,
        matches(RegExp(r'^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$')),
      );
    });

    testWidgets('a send that fails keeps the draft, and sending again uses the same key', (
      tester,
    ) async {
      final (app, menu) = await start(tester);
      await enterTable(tester, '12');
      await tapTile(tester, menu.cola);
      app.backend.loseSendAnswers = 2;

      await send(tester);
      expect(find.text(sendMaybeFailedMessage), findsOneWidget);
      expect(find.byKey(const Key('draft-line-0')), findsOneWidget);
      expect(find.byKey(const Key('no-connection')), findsOneWidget);
      expect(sendEnabled(tester), isFalse);

      // The next poll finds the server again. The order had reached it, so
      // sending again is answered from the first request.
      await tester.pump(Polling.pollInterval);
      await tester.pumpAndSettle();
      await send(tester);

      expect(app.backend.orders, hasLength(1));
      expect(find.byKey(const Key('draft-line-0')), findsNothing);
      expect(app.backend.orderWrites.map((w) => w.key).toSet(), hasLength(1));
    });

    testWidgets('changing the draft after a failed send uses a new key', (tester) async {
      final (app, menu) = await start(tester);
      await enterTable(tester, '12');
      await tapTile(tester, menu.cola);
      app.backend.loseSendAnswers = 2;
      await send(tester);
      await tester.pump(Polling.pollInterval);
      await tester.pumpAndSettle();

      await tapTile(tester, menu.beer);
      await send(tester);

      expect(app.backend.orderWrites.map((w) => w.key).toSet(), hasLength(2));
      expect((app.backend.orders.last['lines'] as List).map((l) => l['name']), ['Cola', 'Beer']);
    });

    testWidgets('changing the table after a failed send uses a new key', (tester) async {
      final (app, menu) = await start(tester);
      await enterTable(tester, '12');
      await tapTile(tester, menu.cola);
      app.backend.loseSendAnswers = 2;
      await send(tester);
      await tester.pump(Polling.pollInterval);
      await tester.pumpAndSettle();

      await enterTable(tester, '14');
      await send(tester);

      expect(app.backend.orderWrites.map((w) => w.key).toSet(), hasLength(2));
      expect(app.backend.orders.map((o) => o['tableLabel']), ['12', '14']);
      expect(find.text('Order for table 14 sent'), findsOneWidget);
    });

    testWidgets('a deactivated item is removed from the draft and the rest kept', (tester) async {
      final (app, menu) = await start(tester);
      await enterTable(tester, '12');
      await tapTile(tester, menu.cola);
      await tapTile(tester, menu.beer);
      app.backend.items.firstWhere((i) => i['id'] == menu.beer)['active'] = false;

      await send(tester);

      expect(find.text('Beer no longer available'), findsOneWidget);
      expect(app.backend.orders, isEmpty);
      expect(find.byKey(Key('menu-tile-${menu.beer}')), findsNothing);
      expect(find.byKey(const Key('draft-line-0')), findsOneWidget);
      expect(find.byKey(const Key('draft-line-1')), findsNothing);
      expect(total(tester), 'CHF 4.50');
    });

    testWidgets('a deleted item is removed from the draft and the rest kept', (tester) async {
      final (app, menu) = await start(tester);
      await enterTable(tester, '12');
      await tapTile(tester, menu.cola);
      await tapTile(tester, menu.beer);
      app.backend.items.removeWhere((i) => i['id'] == menu.beer);

      await send(tester);

      expect(find.text('Deleted items no longer available'), findsOneWidget);
      expect(app.backend.orders, isEmpty);
      expect(find.byKey(Key('menu-tile-${menu.beer}')), findsNothing);
      expect(find.byKey(const Key('draft-line-0')), findsOneWidget);
      expect(find.byKey(const Key('draft-line-1')), findsNothing);
      expect(total(tester), 'CHF 4.50');
    });

    testWidgets('without a connection a banner shows and sending is blocked', (tester) async {
      final (app, menu) = await start(tester);
      await enterTable(tester, '12');
      await tapTile(tester, menu.cola);
      expect(sendEnabled(tester), isTrue);

      app.backend.offline = true;
      await tester.pump(Polling.pollInterval);
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('no-connection')), findsOneWidget);
      expect(sendEnabled(tester), isFalse);

      app.backend.offline = false;
      await tester.pump(Polling.pollInterval);
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('no-connection')), findsNothing);
      expect(sendEnabled(tester), isTrue);
    });

    testWidgets('works on a phone-sized screen', (tester) async {
      final (app, menu) = await start(tester, size: const Size(400, 800));
      await enterTable(tester, '3');
      await tapTile(tester, menu.cola);
      await send(tester);

      expect(app.backend.orders.single['status'], 'sent');
      expect(tester.takeException(), isNull);
    });

    testWidgets('on a phone a long draft scrolls and keeps the newest line in view', (
      tester,
    ) async {
      final (app, _) = await start(tester, size: const Size(400, 800));
      final mains = app.backend.addCategory('Mains');
      final ids = [
        for (var i = 1; i <= 8; i++)
          app.backend.addItem(mains, 'Zürcher Geschnetzeltes mit Rösti $i', '38.50'),
      ];
      await tester.pump(Polling.pollInterval);
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.byKey(Key('category-chip-$mains')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(Key('category-chip-$mains')));
      await tester.pumpAndSettle();

      await enterTable(tester, '3');
      for (final id in ids) {
        await tester.scrollUntilVisible(
          find.byKey(Key('menu-tile-$id')),
          100,
          scrollable: find.descendant(of: find.byType(GridView), matching: find.byType(Scrollable)),
        );
        // Fully into view, so the tap does not land on the order panel below.
        await tester.ensureVisible(find.byKey(Key('menu-tile-$id')));
        await tester.pumpAndSettle();
        await tapTile(tester, id);
      }

      final list = tester.getRect(find.byKey(const Key('draft-lines')));
      expect(list.height, lessThanOrEqualTo(800 * 0.3));
      final newest = tester.getRect(find.byKey(const Key('draft-line-7')));
      expect(newest.top, greaterThanOrEqualTo(list.top));
      expect(newest.bottom, lessThanOrEqualTo(list.bottom + 0.5));
      expect(sendLabel(tester), 'Send (8)');

      await send(tester);
      expect((app.backend.orders.single['lines'] as List).length, 8);
      expect(tester.takeException(), isNull);
    });

    testWidgets('on a phone an empty draft leaves the space to the menu', (tester) async {
      await start(tester, size: const Size(400, 800));

      expect(find.byKey(const Key('draft-lines')), findsNothing);
      expect(
        tester.getSize(find.byType(GridView)).height,
        greaterThan(tester.getSize(find.byKey(const Key('order-panel'))).height),
      );
    });
  });

  group('table groups', () {
    testWidgets('selecting a group shows only its tables', (tester) async {
      final rows = _Rows();
      await start(tester, setup: rows.addTo);
      await openPicker(tester);

      expect(tabSelected(tester, null), isTrue);
      await selectTab(tester, rows.row2);

      expect(tabSelected(tester, rows.row2), isTrue);
      expect(shownChips(tester), ['3', '4']);
    });

    testWidgets('"All" shows every active table, ungrouped ones included', (tester) async {
      final rows = _Rows();
      await start(tester, setup: rows.addTo);
      await selectTab(tester, rows.row1);
      await selectTab(tester, null);

      expect(shownChips(tester), ['1', '2', '3', '4', '31', 'T9']);
    });

    testWidgets('groups get tabs in admin order, a group without active tables none', (
      tester,
    ) async {
      final rows = _Rows();
      await start(tester, setup: rows.addTo);
      await openPicker(tester);

      expect(groupTab(rows.row1), findsOneWidget);
      expect(groupTab(rows.terrace), findsNothing);
      final xs = [
        for (final id in [null, rows.row1, rows.row2, rows.row3])
          tester.getTopLeft(groupTab(id)).dx,
      ];
      expect(xs, orderedEquals([...xs]..sort()));
    });

    testWidgets('without groups the screen shows all tables without tabs', (tester) async {
      await start(
        tester,
        setup: (b) => b
          ..addTable('1')
          ..addTable('2'),
      );
      await openPicker(tester);

      expect(groupTab(null), findsNothing);
      expect(find.byKey(const Key('table-group-favorite')), findsNothing);
      expect(shownChips(tester), ['1', '2']);
    });

    testWidgets('the selected group stays after sending', (tester) async {
      final rows = _Rows();
      final (app, menu) = await start(tester, setup: rows.addTo);
      await favoriteTab(tester, rows.row1);
      await selectTab(tester, rows.row2);

      await tester.tap(tableChip('3'));
      await tapTile(tester, menu.cola);
      await send(tester);

      expect(app.backend.orders.single['tableLabel'], '3');
      await openPicker(tester);
      expect(tabSelected(tester, rows.row2), isTrue);
      expect(shownChips(tester), ['3', '4']);
    });

    testWidgets('opens on the stored favorite', (tester) async {
      final rows = _Rows();
      final (app, _) = await start(
        tester,
        setup: (b) {
          rows.addTo(b);
          SharedPreferences.setMockInitialValues({annaFavoriteKey(b): rows.row2});
        },
      );
      await openPicker(tester);

      expect(tabSelected(tester, rows.row2), isTrue);
      expect(shownChips(tester), ['3', '4']);
      final star = tester.widget<IconButton>(find.byKey(const Key('table-group-favorite')));
      expect((star.icon as Icon).icon, Icons.star);
      expect(await storedFavorite(app, 'anna'), rows.row2);
    });

    testWidgets('the star sets the favorite, which applies on the next app start', (
      tester,
    ) async {
      final rows = _Rows();
      final (app, _) = await start(tester, setup: rows.addTo);
      await selectTab(tester, rows.row3);
      await tester.tap(find.byKey(const Key('table-group-favorite')));
      await tester.pumpAndSettle();
      expect(await storedFavorite(app, 'anna'), rows.row3);

      // App restart: the stored session logs Anna in again on a new screen.
      await app.start();
      await openPicker(tester);

      expect(tabSelected(tester, rows.row3), isTrue);
      expect(shownChips(tester), ['31']);
    });

    testWidgets('changing the favorite keeps the order being built', (tester) async {
      final rows = _Rows();
      final (app, menu) = await start(tester, setup: rows.addTo);
      await favoriteTab(tester, rows.row2);
      await tester.tap(tableChip('3'));
      await tapTile(tester, menu.cola);
      await tapTile(tester, menu.pizza);

      await favoriteTab(tester, rows.row3);

      expect(await storedFavorite(app, 'anna'), rows.row3);
      expect(tabSelected(tester, rows.row3), isTrue);
      expect(find.byKey(const Key('draft-line-0')), findsOneWidget);
      expect(find.byKey(const Key('draft-line-1')), findsOneWidget);
      expect(
        tester.widget<TextField>(find.byKey(const Key('table-input'))).controller!.text,
        '3',
      );
      await send(tester);
      expect(app.backend.orders.single['tableLabel'], '3');
      expect(app.backend.orders.single['lines'], hasLength(2));
    });

    testWidgets('selecting a tab keeps the favorite', (tester) async {
      final rows = _Rows();
      final (app, _) = await start(tester, setup: rows.addTo);
      await favoriteTab(tester, rows.row2);

      await selectTab(tester, rows.row1);
      await selectTab(tester, null);

      expect(await storedFavorite(app, 'anna'), rows.row2);
    });

    testWidgets('each user opens on their own favorite', (tester) async {
      final rows = _Rows();
      final (app, _) = await start(
        tester,
        setup: (b) {
          rows.addTo(b);
          b.addStaff('ben', 'waiter', '2222', displayName: 'Ben');
        },
      );
      await favoriteTab(tester, rows.row2);
      await closePicker(tester);
      await app.logout();

      await app.login('ben', '2222');
      await openPicker(tester);
      expect(tabSelected(tester, null), isTrue);
      await favoriteTab(tester, rows.row1);
      await closePicker(tester);
      await app.logout();

      await app.login('anna', '4711');
      await openPicker(tester);
      expect(tabSelected(tester, rows.row2), isTrue);
      expect(await storedFavorite(app, 'ben'), rows.row1);
    });

    testWidgets('opens on "All" when the favorite was deleted or has no active tables', (
      tester,
    ) async {
      final rows = _Rows();
      final (app, _) = await start(tester, setup: rows.addTo);
      await favoriteTab(tester, rows.row3);

      // The only table of "Row 3" is deactivated: back to "All" on the next
      // poll, also in the open picker.
      app.backend.tables.firstWhere((t) => t['number'] == '31')['active'] = false;
      await tester.pump(Polling.pollInterval);
      await tester.pumpAndSettle();
      expect(groupTab(rows.row3), findsNothing);
      expect(tabSelected(tester, null), isTrue);

      // The favorite is kept, but the next start opens on "All".
      await app.start();
      await openPicker(tester);
      expect(tabSelected(tester, null), isTrue);
      expect(await storedFavorite(app, 'anna'), rows.row3);

      // A deleted favorite group also opens on "All".
      await selectTab(tester, rows.row1);
      await tester.tap(find.byKey(const Key('table-group-favorite')));
      await tester.pumpAndSettle();
      app.backend.tableGroups.removeWhere((g) => g['id'] == rows.row1);
      for (final t in app.backend.tables.where((t) => t['groupId'] == rows.row1)) {
        t['groupId'] = null;
      }
      await app.start();
      await openPicker(tester);
      expect(groupTab(rows.row1), findsNothing);
      expect(tabSelected(tester, null), isTrue);
    });

    for (final (name, size) in [
      ('phone', const Size(400, 800)),
      ('tablet', const Size(1280, 900)),
    ]) {
      testWidgets('on a $name the field in the picker is narrow and a typed table of another group is sent', (
        tester,
      ) async {
        final rows = _Rows();
        final (app, menu) = await start(tester, size: size, setup: rows.addTo);
        await selectTab(tester, rows.row1);

        expect(tester.getSize(find.byKey(const Key('table-input'))).width, 110);
        expect(
          find.descendant(
            of: find.byKey(const Key('table-input')),
            matching: find.byIcon(Icons.table_restaurant),
          ),
          findsNothing,
        );
        // The tabs sit above the field in the picker.
        expect(
          tester.getCenter(groupTab(rows.row1)).dy,
          lessThan(tester.getCenter(find.byKey(const Key('table-input'))).dy),
        );

        await enterTable(tester, '31');
        expect(pickerOpen(), isFalse);
        expect(tableLineLabel(tester), 'Table 31 · Row 3');
        await tapTile(tester, menu.cola);
        await send(tester);

        expect(app.backend.orders.single['tableLabel'], '31');
        await openPicker(tester);
        expect(tabSelected(tester, rows.row1), isTrue);
        expect(tester.takeException(), isNull);
      });

      testWidgets('on a $name a chosen table leaves only the table line', (tester) async {
        final rows = _Rows();
        await start(tester, size: size, setup: rows.addTo);
        expect(tableLineLabel(tester), 'Choose table');
        expect(shownChips(tester), isEmpty);

        await selectTab(tester, rows.row2);
        await tester.tap(tableChip('3'));
        await tester.pumpAndSettle();

        expect(pickerOpen(), isFalse);
        expect(tableLineLabel(tester), 'Table 3 · Row 2');
        expect(shownChips(tester), isEmpty);
        expect(groupTab(null), findsNothing);
        expect(find.byKey(const Key('table-input')), findsNothing);
        expect(tester.takeException(), isNull);
      });
    }

    testWidgets('changing the table keeps the order being built', (tester) async {
      final rows = _Rows();
      final (app, menu) = await start(tester, setup: rows.addTo);
      await selectTab(tester, rows.row2);
      await tester.tap(tableChip('3'));
      await tapTile(tester, menu.cola);
      await tapTile(tester, menu.pizza);

      await tester.tap(tableLine());
      await tester.pumpAndSettle();
      await selectTab(tester, null);
      await tester.tap(tableChip('T9'));
      await tester.pumpAndSettle();

      expect(tableLineLabel(tester), 'Table T9');
      expect(find.byKey(const Key('draft-line-1')), findsOneWidget);
      await send(tester);
      expect(app.backend.orders.single['tableLabel'], 'T9');
      expect(app.backend.orders.single['lines'], hasLength(2));
    });

    testWidgets('the selected group and the favorite stay when the picker is closed and reopened', (
      tester,
    ) async {
      final rows = _Rows();
      await start(tester, setup: rows.addTo);
      await favoriteTab(tester, rows.row1);
      await selectTab(tester, rows.row2);

      await closePicker(tester);
      await openPicker(tester);

      expect(tabSelected(tester, rows.row2), isTrue);
      expect(find.descendant(of: groupTab(rows.row1), matching: find.byIcon(Icons.star)),
          findsOneWidget);
    });

    testWidgets('the open picker shows tables added meanwhile', (tester) async {
      final (app, _) = await start(tester, setup: (b) => b.addTable('1'));
      await openPicker(tester);
      expect(shownChips(tester), ['1']);

      app.backend.addTable('2');
      await tester.pump(Polling.pollInterval);
      await tester.pumpAndSettle();

      expect(shownChips(tester), ['1', '2']);
    });

    testWidgets('the picker closes when the session ends while it is open', (tester) async {
      final (app, _) = await start(tester, setup: (b) => b.addTable('1'));
      await openPicker(tester);

      app.backend.expireAllSessions();
      await tester.pump(Polling.pollInterval);
      await tester.pumpAndSettle();

      expect(app.loginScreen, findsOneWidget);
      expect(pickerOpen(), isFalse);
      expect(tester.takeException(), isNull);
    });

    testWidgets('products can be added first; sending without a table opens the picker', (
      tester,
    ) async {
      final rows = _Rows();
      final (app, menu) = await start(tester, setup: rows.addTo);
      await tapTile(tester, menu.cola);
      await tapTile(tester, menu.beer);
      expect(pickerOpen(), isFalse);
      expect(tableLineLabel(tester), 'Choose table');

      await tester.tap(sendButton());
      await tester.pumpAndSettle();

      expect(pickerOpen(), isTrue);
      expect(app.backend.orders, isEmpty);
      expect(find.byKey(const Key('table-line-error')), findsOneWidget);
      await tester.tap(tableChip('4'));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('table-line-error')), findsNothing);
      expect(find.byKey(const Key('draft-line-1')), findsOneWidget);

      await send(tester);
      expect(app.backend.orders.single['tableLabel'], '4');
      expect(pickerOpen(), isFalse);
      expect(tableLineLabel(tester), 'Choose table');
    });
  });

  group('phone navigation', () {
    Finder destinations() => find.descendant(
      of: find.byType(NavigationBar),
      matching: find.byType(NavigationDestination),
    );

    testWidgets('waiters see their three sections in the bottom bar', (tester) async {
      await start(tester, size: const Size(400, 800));

      expect(destinations(), findsNWidgets(3));
      expect(find.byKey(const Key('nav-more')), findsNothing);
    });

    testWidgets('admins reach the admin sections through More', (tester) async {
      await start(tester, size: const Size(400, 800), admin: true);
      expect(destinations(), findsNWidgets(4));

      await tester.tap(find.byKey(const Key('nav-more')));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Tables'));
      await tester.pumpAndSettle();

      expect(find.descendant(of: find.byType(AppBar), matching: find.text('Tables')), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  });

  group('history', () {
    testWidgets('lists sent orders newest first with time, waiter, total, and state', (
      tester,
    ) async {
      final (app, menu) = await start(tester);
      final ben = app.backend.staff.firstWhere((s) => s.username == 'boss');
      app.backend.addSentOrder('12', ben, [(menu.cola, 2)], sentAt: '2026-10-29T18:30:00Z');
      final voided = app.backend.addSentOrder('5', ben, [(menu.pizza, 1)]);
      voided
        ..['status'] = 'voided'
        ..['voidReason'] = 'test';
      await openHistory(tester);

      expect(
        tester.getTopLeft(find.text('Table 5')).dy,
        lessThan(tester.getTopLeft(find.text('Table 12')).dy),
      );
      expect(find.textContaining('Boss · Voided'), findsOneWidget);
      expect(find.text('CHF 9.00'), findsOneWidget);
    });

    testWidgets('an order sent on another device appears within one poll', (tester) async {
      final (app, menu) = await start(tester);
      await openHistory(tester);
      expect(find.text('No orders sent on this day.'), findsOneWidget);

      app.backend.addSentOrder('7', app.backend.staff.first, [(menu.beer, 1)]);
      await tester.pump(Polling.pollInterval);
      await tester.pumpAndSettle();
      expect(find.text('Table 7'), findsOneWidget);
    });

    testWidgets('another day can be selected', (tester) async {
      final (app, menu) = await start(tester);
      final now = DateTime.now();
      final yesterday = DateTime(now.year, now.month, now.day - 1);
      final date =
          '${yesterday.year}-${yesterday.month.toString().padLeft(2, '0')}-'
          '${yesterday.day.toString().padLeft(2, '0')}';
      app.backend.addSentOrder('9', app.backend.staff.first, [
        (menu.cola, 1),
      ], sentAt: '${date}T12:00:00Z');
      await openHistory(tester);

      await tester.tap(find.byKey(const Key('history-prev-day')));
      await tester.pumpAndSettle();

      expect(find.text('Table 9'), findsOneWidget);
      expect(find.text('Today'), findsNothing);
      await tester.tap(find.byKey(const Key('history-next-day')));
      await tester.pumpAndSettle();
      expect(find.text('Today'), findsOneWidget);
    });

    testWidgets('waiters see the order lines but cannot cancel or void', (tester) async {
      final (app, menu) = await start(tester);
      final order = app.backend.addSentOrder('12', app.backend.staff.first, [
        (menu.cola, 2),
        (menu.pizza, 1),
      ]);
      await openHistory(tester);
      await tester.tap(find.text('Table 12'));
      await tester.pumpAndSettle();

      expect(find.text('Table 12 · #${order['id']}'), findsOneWidget);
      expect(find.text('2 × Cola'), findsOneWidget);
      expect(total(tester), 'CHF 27.00');
      expect(find.byKey(Key('line-cancel-${lineOf(order, 'Cola')['id']}')), findsNothing);
      expect(find.byKey(const Key('order-void')), findsNothing);
    });

    testWidgets('an admin cancels a line with a reason', (tester) async {
      final (app, menu) = await start(tester, admin: true);
      final order = app.backend.addSentOrder('12', app.backend.staff.first, [
        (menu.cola, 2),
        (menu.pizza, 1),
      ]);
      final pizza = lineOf(order, 'Margherita')['id'];
      await openHistory(tester);
      await tester.tap(find.text('Table 12'));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(Key('line-cancel-$pizza')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('dialog-submit')));
      await tester.pumpAndSettle();
      expect(find.text('Reason is required'), findsOneWidget);
      await enterReason(tester, 'guest changed mind');

      expect(find.textContaining('Cancelled by Boss: guest changed mind'), findsOneWidget);
      expect(total(tester), 'CHF 9.00');
      expect(find.byKey(Key('line-cancel-$pizza')), findsNothing);
      expect(
        tester.widget<Text>(find.text('1 × Margherita')).style?.decoration,
        TextDecoration.lineThrough,
      );
      final write = app.backend.orderWrites.single;
      expect(write.path, '/admin/orders/${order['id']}/lines/$pizza/cancel');
      expect(write.key, isNotNull);
    });

    testWidgets('an admin voids an order', (tester) async {
      final (app, menu) = await start(tester, admin: true);
      final order = app.backend.addSentOrder('12', app.backend.staff.first, [(menu.cola, 2)]);
      await openHistory(tester);
      await tester.tap(find.text('Table 12'));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const Key('order-void')));
      await tester.pumpAndSettle();
      await enterReason(tester, 'wrong table');

      expect(order['status'], 'voided');
      expect(find.text('Voided by Boss: wrong table'), findsOneWidget);
      expect(total(tester), 'CHF 0.00');
      expect(find.byKey(const Key('order-void')), findsNothing);

      await tester.pageBack();
      await tester.pumpAndSettle();
      expect(find.textContaining('Voided'), findsOneWidget);
    });
  });
}
