import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:paynash_pos/admin/printers_api.dart';
import 'package:paynash_pos/admin/printers_screen.dart';
import 'package:paynash_pos/api/api_client.dart';
import 'package:paynash_pos/auth/token_store.dart';
import 'package:paynash_pos/orders/order_history_screen.dart' show formatTime;

import 'support/app_harness.dart';
import 'support/fake_backend.dart';

/// Logs in on the History tab (or as an admin), with Cola and Margherita on
/// the menu.
Future<(AppHarness, int, int)> start(WidgetTester tester, {bool admin = false}) async {
  final app = AppHarness(tester);
  final b = app.backend;
  b.addStaff('anna', 'waiter', '4711', displayName: 'Anna');
  b.addStaff('boss', 'admin', '1111', displayName: 'Boss');
  final cola = b.addItem(b.addCategory('Drinks'), 'Cola', '4.50');
  final pizza = b.addItem(b.addCategory('Pizzas'), 'Margherita', '18.00');
  await app.start();
  await app.login(admin ? 'boss' : 'anna', admin ? '1111' : '4711');
  return (app, cola, pizza);
}

Future<void> open(WidgetTester tester, String section) async {
  await tester.tap(find.text(section));
  await tester.pumpAndSettle();
}

void main() {
  group('print status', () {
    testWidgets('a failed ticket is flagged in the history with its error', (tester) async {
      final (app, cola, pizza) = await start(tester);
      final anna = app.backend.staff.first;
      final failed = app.backend.addSentOrder('12', anna, [(pizza, 1)]);
      app.backend.addTicket(failed, status: 'failed', error: 'printer offline');
      final ok = app.backend.addSentOrder('3', anna, [(cola, 1)]);
      app.backend.addTicket(ok, printer: 'Bar');

      await open(tester, 'History');

      expect(find.textContaining('Ticket failed: printer offline'), findsOneWidget);
      final failedIcon = tester.widget<Icon>(find.byKey(Key('print-status-${failed['id']}')));
      expect(failedIcon.icon, Icons.print_disabled);
      final okIcon = tester.widget<Icon>(find.byKey(Key('print-status-${ok['id']}')));
      expect(okIcon.icon, Icons.print);
    });

    testWidgets('a waiter reprints a failed ticket and the warning goes away', (tester) async {
      final (app, _, pizza) = await start(tester);
      final order = app.backend.addSentOrder('12', app.backend.staff.first, [(pizza, 1)]);
      final ticket = app.backend.addTicket(order, status: 'failed', error: 'paper end');
      await open(tester, 'History');
      await tester.tap(find.byKey(Key('history-order-${order['id']}')));
      await tester.pumpAndSettle();

      expect(find.text('Kitchen ticket failed: paper end'), findsOneWidget);
      await tester.tap(find.byKey(Key('print-warning-reprint-${ticket['id']}')));
      await tester.pumpAndSettle();

      final tickets = order['tickets'] as List;
      expect(tickets, hasLength(2));
      expect((tickets.last as Map)['kind'], 'reprint');
      expect(find.byKey(Key('print-warning-${ticket['id']}')), findsNothing);
      expect(find.text('Failed: paper end · reprinted'), findsOneWidget);
      expect(find.text('Kitchen reprint'), findsOneWidget);

      await tester.pageBack();
      await tester.pumpAndSettle();
      expect(find.textContaining('Ticket failed'), findsNothing);
    });

    testWidgets('a ticket still printing cannot be reprinted yet', (tester) async {
      final (app, cola, _) = await start(tester);
      final order = app.backend.addSentOrder('12', app.backend.staff.first, [(cola, 1)]);
      final ticket = app.backend.addTicket(order, printer: 'Bar', status: 'pending');
      await open(tester, 'History');
      await tester.tap(find.byKey(Key('history-order-${order['id']}')));
      await tester.pumpAndSettle();

      expect(find.text('Printing…'), findsOneWidget);
      final button = tester.widget<TextButton>(find.byKey(Key('ticket-reprint-${ticket['id']}')));
      expect(button.onPressed, isNull);
    });

    testWidgets('an old ticket without a printer still shows its error', (tester) async {
      final (app, _, pizza) = await start(tester);
      final order = app.backend.addSentOrder('12', app.backend.staff.first, [(pizza, 1)]);
      app.backend.addTicket(order, printer: null, status: 'failed', error: 'no printer configured');
      await open(tester, 'History');
      await tester.tap(find.byKey(Key('history-order-${order['id']}')));
      await tester.pumpAndSettle();

      expect(find.text('Ticket failed: no printer configured'), findsOneWidget);
    });
  });

  group('print status details', () {
    testWidgets('the history tells waiting, unclear, and failed tickets apart with the reason', (
      tester,
    ) async {
      final (app, cola, pizza) = await start(tester);
      final anna = app.backend.staff.first;
      final waiting = app.backend.addSentOrder('1', anna, [(cola, 1)]);
      app.backend.addTicket(
        waiting,
        printer: 'Bar',
        status: 'pending',
        waitingReason: 'paper end',
      );
      final unclear = app.backend.addSentOrder('2', anna, [(pizza, 1)]);
      app.backend.addTicket(unclear, status: 'unclear', error: 'no answer from printer');
      final failed = app.backend.addSentOrder('3', anna, [(pizza, 1)]);
      app.backend.addTicket(failed, status: 'failed', error: 'device ID not found on the printer');

      await open(tester, 'History');

      expect(find.textContaining('Ticket waiting: paper end'), findsOneWidget);
      expect(find.textContaining('Ticket unclear: no answer from printer'), findsOneWidget);
      expect(find.textContaining('Ticket failed: device ID not found'), findsOneWidget);
      Icon icon(Map<String, dynamic> o) =>
          tester.widget<Icon>(find.byKey(Key('print-status-${o['id']}')));
      expect(icon(waiting).icon, Icons.hourglass_top);
      expect(icon(unclear).icon, Icons.help_outline);
      expect(icon(failed).icon, Icons.print_disabled);
    });

    testWidgets('an unclear ticket asks to check the pile and shows its number', (tester) async {
      final (app, _, pizza) = await start(tester);
      final order = app.backend.addSentOrder('12', app.backend.staff.first, [(pizza, 1)]);
      final ticket = app.backend.addTicket(
        order,
        status: 'unclear',
        error: 'no answer from printer',
        label: 'KITCHEN 0042',
      );
      await open(tester, 'History');
      await tester.tap(find.byKey(Key('history-order-${order['id']}')));
      await tester.pumpAndSettle();

      expect(find.text('Kitchen ticket unclear: no answer from printer'), findsOneWidget);
      expect(
        find.text('Check the tickets at the printer. Reprint only if it is missing.'),
        findsOneWidget,
      );
      expect(find.text('Kitchen ticket · KITCHEN 0042'), findsOneWidget);

      await tester.tap(find.byKey(Key('print-warning-reprint-${ticket['id']}')));
      await tester.pumpAndSettle();
      expect(find.byKey(Key('print-warning-${ticket['id']}')), findsNothing);
    });

    testWidgets('a waiting ticket shows why it waits and cannot be reprinted', (tester) async {
      final (app, cola, _) = await start(tester);
      final order = app.backend.addSentOrder('12', app.backend.staff.first, [(cola, 1)]);
      final ticket = app.backend.addTicket(
        order,
        printer: 'Bar',
        status: 'pending',
        waitingReason: 'cover open',
      );
      await open(tester, 'History');
      await tester.tap(find.byKey(Key('history-order-${order['id']}')));
      await tester.pumpAndSettle();

      expect(find.text('Waiting: cover open'), findsOneWidget);
      final button = tester.widget<TextButton>(find.byKey(Key('ticket-reprint-${ticket['id']}')));
      expect(button.onPressed, isNull);
    });

    testWidgets('a line cancelled at a station says who cancelled it and where', (tester) async {
      final (app, cola, pizza) = await start(tester);
      final order = app.backend.addSentOrder('12', app.backend.staff.first, [
        (cola, 1),
        (pizza, 1),
      ]);
      final lines = (order['lines'] as List).cast<Map<String, dynamic>>();
      lines[0]
        ..['status'] = 'cancelled'
        ..['cancelReason'] = 'sold out'
        ..['cancelledBy'] = 'Anna'
        ..['cancelledAtStation'] = 'Station Bar';
      lines[1]
        ..['status'] = 'cancelled'
        ..['cancelReason'] = 'wrong table'
        ..['cancelledBy'] = 'Boss';
      await open(tester, 'History');
      await tester.tap(find.byKey(Key('history-order-${order['id']}')));
      await tester.pumpAndSettle();

      expect(find.text('Cancelled by Anna at Station Bar: sold out'), findsOneWidget);
      expect(find.text('Cancelled by Boss: wrong table'), findsOneWidget);
    });
  });

  group('printer setup', () {
    int category(AppHarness app, String name) =>
        app.backend.categories.firstWhere((c) => c['name'] == name)['id'] as int;

    testWidgets('an admin adds the bar printer for a category and runs a test print', (tester) async {
      final (app, _, _) = await start(tester, admin: true);
      app.backend.addPrinter('Kitchen', categoryIds: [category(app, 'Pizzas')]);
      await open(tester, 'Printers');
      expect(find.text('Not printed: Drinks'), findsOneWidget);

      await tester.tap(find.byKey(const Key('printer-add')));
      await tester.pumpAndSettle();
      await tester.enterText(find.byKey(const Key('printer-name')), 'Bar');
      await tester.enterText(find.byKey(const Key('printer-address')), '192.168.1.51');
      await tester.tap(find.byKey(const Key('printer-category-Drinks')));
      await tester.tap(find.byKey(const Key('printer-save')));
      await tester.pumpAndSettle();

      expect(app.backend.printers.last, containsPair('printsTickets', true));
      expect(app.backend.printers.last['categoryIds'], [category(app, 'Drinks')]);
      expect(find.byKey(const Key('printer-Bar')), findsOneWidget);
      expect(find.byKey(const Key('printer-unprinted')), findsNothing);
      expect(
        tester.widget<Text>(find.byKey(const Key('printer-info-Bar'))).data,
        contains('Tickets: Drinks'),
      );

      await tester.tap(find.byKey(const Key('printer-test-Bar')));
      await tester.pumpAndSettle();
      expect(app.backend.testPrints, ['Bar']);
      expect(find.text('Test print sent to Bar'), findsOneWidget);
    });

    testWidgets('a category can go to two printers', (tester) async {
      final (app, _, _) = await start(tester, admin: true);
      app.backend.addPrinter('Kitchen', categoryIds: [category(app, 'Pizzas')]);
      await open(tester, 'Printers');

      await tester.tap(find.byKey(const Key('printer-add')));
      await tester.pumpAndSettle();
      await tester.enterText(find.byKey(const Key('printer-name')), 'Pass');
      await tester.enterText(find.byKey(const Key('printer-address')), '192.168.1.52');
      await tester.tap(find.byKey(const Key('printer-category-Pizzas')));
      await tester.tap(find.byKey(const Key('printer-category-Drinks')));
      await tester.tap(find.byKey(const Key('printer-save')));
      await tester.pumpAndSettle();

      expect(app.backend.printers, hasLength(2));
      expect(app.backend.printers.last['categoryIds'],
          [category(app, 'Pizzas'), category(app, 'Drinks')]);
      expect(
        tester.widget<Text>(find.byKey(const Key('printer-info-Pass'))).data,
        contains('Tickets: Drinks, Pizzas'),
      );
    });

    testWidgets('a salon adds a receipt printer', (tester) async {
      final (app, _, _) = await start(tester, admin: true);
      app.backend.salon.useSalon();
      // The app picks up the changed features when it comes back to the foreground.
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pumpAndSettle();
      await open(tester, 'Printers');

      await tester.tap(find.byKey(const Key('printer-add')));
      await tester.pumpAndSettle();
      await tester.enterText(find.byKey(const Key('printer-name')), 'Counter');
      await tester.enterText(find.byKey(const Key('printer-address')), '192.168.1.60');
      await tester.tap(find.byKey(const Key('printer-tickets')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('printer-categories')), findsNothing);
      await tester.tap(find.byKey(const Key('printer-receipts')));
      await tester.tap(find.byKey(const Key('printer-save')));
      await tester.pumpAndSettle();

      expect(app.backend.printers.single, containsPair('printsReceipts', true));
      expect(app.backend.printers.single, containsPair('printsTickets', false));
      expect(
        tester.widget<Text>(find.byKey(const Key('printer-info-Counter'))).data,
        contains('Receipts'),
      );
    });

    testWidgets('a hosted installation shows that printing needs a device in the restaurant', (
      tester,
    ) async {
      final (app, _, _) = await start(tester, admin: true);
      app.backend.directPrinting = false;
      app.backend.addPrinter('Kitchen');
      await open(tester, 'Printers');

      expect(find.text('Printing needs a device in the restaurant'), findsOneWidget);
      expect(find.byKey(const Key('printer-search')), findsNothing);
      expect(find.byKey(const Key('printer-test-Kitchen')), findsNothing);
      expect(find.byKey(const Key('printer-Kitchen')), findsOneWidget);
    });

    testWidgets('an on-site installation offers printer search and test print', (tester) async {
      final (app, _, _) = await start(tester, admin: true);
      app.backend.addPrinter('Kitchen');
      await open(tester, 'Printers');

      expect(find.byKey(const Key('printer-needs-device')), findsNothing);
      expect(find.byKey(const Key('printer-search')), findsOneWidget);
      expect(find.byKey(const Key('printer-test-Kitchen')), findsOneWidget);
    });

    testWidgets('a failed test print shows the printer error', (tester) async {
      final (app, _, _) = await start(tester, admin: true);
      app.backend.addPrinter('Kitchen');
      app.backend.testPrintErrors['Kitchen'] = 'cover open';
      await open(tester, 'Printers');

      await tester.tap(find.byKey(const Key('printer-test-Kitchen')));
      await tester.pumpAndSettle();

      expect(find.text('Test print on Kitchen failed: cover open'), findsOneWidget);
    });

    testWidgets('the printer list shows the status and when each station was last seen', (
      tester,
    ) async {
      final (app, _, _) = await start(tester, admin: true);
      app.backend.addPrinter('Bar');
      app.backend.printers.first
        ..['status'] = 'paper end'
        ..['stations'] = [
          {'id': 1, 'name': 'Station Bar', 'lastSeenAt': '2026-10-29T18:30:02Z'},
          {'id': 2, 'name': 'Spare tablet', 'lastSeenAt': null},
        ];
      await open(tester, 'Printers');

      final info = tester.widget<Text>(find.byKey(const Key('printer-info-Bar'))).data!;
      expect(info, contains('Status: paper end'));
      expect(info, contains('Station Bar: last seen ${formatTime(DateTime.parse('2026-10-29T18:30:02Z'))}'));
      expect(info, contains('Spare tablet: never connected'));
    });

    group('search', () {
      void seedFound(FakeBackend b) {
        b.addPrinter('Bar', address: '192.168.1.50');
        b.foundPrinters['192.168.1'] = [
          {'address': '192.168.1.50', 'state': 'READY', 'hint': null},
          {'address': '192.168.1.77', 'state': 'EPOS_OFF', 'hint': null},
          {'address': '192.168.1.115', 'state': 'READY', 'hint': null},
          {'address': '192.168.1.116', 'state': 'READY', 'hint': 'The device ID is not local_printer'},
        ];
      }

      Future<void> openSearch(WidgetTester tester) async {
        await tester.tap(find.byKey(const Key('printer-search')));
        await tester.pumpAndSettle();
      }

      testWidgets('lists ready, ePOS-Print off, and already added printers of this network', (tester) async {
        final (app, _, _) = await start(tester, admin: true);
        seedFound(app.backend);
        await open(tester, 'Printers');

        await openSearch(tester);

        expect(app.backend.discoverRequests, [null]);
        expect(tester.widget<Text>(find.byKey(const Key('printer-search-summary'))).data,
            'Searched 192.168.1.x in 2.8 s');
        expect(find.byKey(const Key('printer-found-add-192.168.1.115')), findsOneWidget);
        expect(find.byKey(const Key('printer-found-setup-192.168.1.77')), findsOneWidget);
        expect(find.byKey(const Key('printer-found-add-192.168.1.77')), findsNothing);
        expect(find.text('Added as Bar'), findsOneWidget);
        expect(find.byKey(const Key('printer-found-add-192.168.1.50')), findsNothing);
        expect(find.textContaining('The device ID is not local_printer'), findsOneWidget);
        double y(String a) => tester.getTopLeft(find.byKey(Key('printer-found-$a'))).dy;
        expect(y('192.168.1.50'), lessThan(y('192.168.1.77')));
        expect(y('192.168.1.77'), lessThan(y('192.168.1.115')));
      });

      testWidgets('adding a found printer fills in its address', (tester) async {
        final (app, _, _) = await start(tester, admin: true);
        seedFound(app.backend);
        await open(tester, 'Printers');
        await openSearch(tester);

        await tester.tap(find.byKey(const Key('printer-found-add-192.168.1.115')));
        await tester.pumpAndSettle();

        final address = tester.widget<TextField>(find.byKey(const Key('printer-address')));
        expect(address.controller!.text, '192.168.1.115');
        expect(tester.widget<TextField>(find.byKey(const Key('printer-device-id'))).controller!.text,
            'local_printer');
        await tester.enterText(find.byKey(const Key('printer-name')), 'Kitchen');
        await tester.tap(find.byKey(const Key('printer-save')));
        await tester.pumpAndSettle();

        expect(app.backend.printers.last['name'], 'Kitchen');
        expect(app.backend.printers.last['address'], '192.168.1.115');
        expect(find.byKey(const Key('printer-Kitchen')), findsOneWidget);
      });

      testWidgets('an empty result says so', (tester) async {
        final (_, _, _) = await start(tester, admin: true);
        await open(tester, 'Printers');

        await openSearch(tester);

        expect(find.text('No Epson printers found in 192.168.1.x.'), findsOneWidget);
      });

      testWidgets('an unknown device network asks for the network, and an entered one is sent', (tester) async {
        final (app, _, _) = await start(tester, admin: true);
        app.backend.discoveryDeviceNetwork = null;
        app.backend.foundPrinters['10.0.5'] = [
          {'address': '10.0.5.20', 'state': 'READY', 'hint': null},
        ];
        await open(tester, 'Printers');

        await openSearch(tester);
        expect(find.text('Enter the network to search, e.g. 192.168.1'), findsOneWidget);

        await tester.enterText(find.byKey(const Key('printer-search-network')), '8.8.8');
        await tester.tap(find.byKey(const Key('printer-search-start')));
        await tester.pumpAndSettle();
        expect(find.textContaining('Enter a private network'), findsOneWidget);

        await tester.enterText(find.byKey(const Key('printer-search-network')), '10.0.5');
        await tester.tap(find.byKey(const Key('printer-search-start')));
        await tester.pumpAndSettle();

        expect(app.backend.discoverRequests, [null, '8.8.8', '10.0.5']);
        expect(find.byKey(const Key('printer-found-add-10.0.5.20')), findsOneWidget);
      });

      testWidgets('Open setup opens the printer\'s web configuration', (tester) async {
        final backend = FakeBackend()..addStaff('boss', 'admin', '1111');
        backend.sessions['t'] = backend.staff.first;
        seedFound(backend);
        final opened = <Uri>[];
        await tester.pumpWidget(MaterialApp(
          home: PrintersScreen(
            api: PrintersApi(ApiClient(
              baseUrl: 'http://backend',
              tokenStore: InMemoryTokenStore()..token = 't',
              httpClient: backend.client,
            )),
            openUrl: (url) async {
              opened.add(url);
              return true;
            },
          ),
        ));
        await tester.pumpAndSettle();
        await openSearch(tester);

        await tester.tap(find.byKey(const Key('printer-found-setup-192.168.1.77')));
        await tester.pumpAndSettle();

        expect(opened, [Uri.parse('http://192.168.1.77/')]);
      });
    });

    group('delete', () {
      Future<void> openPrinter(WidgetTester tester, String name) async {
        await tester.tap(find.byKey(Key('printer-$name')));
        await tester.pumpAndSettle();
      }

      testWidgets('deletes a printer after confirming, cancelling keeps it', (tester) async {
        final (app, _, _) = await start(tester, admin: true);
        app.backend.addPrinter('Test', address: '192.168.1.99');
        await open(tester, 'Printers');
        await openPrinter(tester, 'Test');

        await tester.tap(find.byKey(const Key('printer-delete')));
        await tester.pumpAndSettle();
        await tester.tap(find.text('Cancel').last);
        await tester.pumpAndSettle();
        expect(app.backend.printers, hasLength(1));

        await tester.tap(find.byKey(const Key('printer-delete')));
        await tester.pumpAndSettle();
        expect(find.text('Delete Test?'), findsOneWidget);
        await tester.tap(find.byKey(const Key('printer-delete-confirm')));
        await tester.pumpAndSettle();

        expect(app.backend.printers, isEmpty);
        expect(find.byKey(const Key('printer-Test')), findsNothing);
      });

      testWidgets('a printer with open tickets can be deactivated instead', (tester) async {
        final (app, _, _) = await start(tester, admin: true);
        app.backend.addPrinter('Kitchen', address: '192.168.1.51');
        app.backend.printersWithOpenTickets.add('Kitchen');
        await open(tester, 'Printers');
        await openPrinter(tester, 'Kitchen');

        await tester.tap(find.byKey(const Key('printer-delete')));
        await tester.pumpAndSettle();
        await tester.tap(find.byKey(const Key('printer-delete-confirm')));
        await tester.pumpAndSettle();

        expect(find.textContaining('still has open tickets'), findsOneWidget);
        expect(app.backend.printers, hasLength(1));
        await tester.tap(find.byKey(const Key('printer-delete-deactivate')));
        await tester.pumpAndSettle();

        expect(app.backend.printers.single['active'], isFalse);
        expect(find.byKey(const Key('printer-save')), findsNothing);
        expect(tester.widget<Text>(find.byKey(const Key('printer-info-Kitchen'))).data, contains('inactive'));
      });

      testWidgets('a new printer has no delete button', (tester) async {
        await start(tester, admin: true);
        await open(tester, 'Printers');

        await tester.tap(find.byKey(const Key('printer-add')));
        await tester.pumpAndSettle();

        expect(find.byKey(const Key('printer-delete')), findsNothing);
      });
    });

    testWidgets('waiters do not see the printer setup', (tester) async {
      await start(tester);
      expect(find.text('Printers'), findsNothing);
    });
  });
}
