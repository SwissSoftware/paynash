import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:paynash_pos/api/api_client.dart';
import 'package:paynash_pos/auth/token_store.dart';
import 'package:paynash_pos/menu/menu_api.dart';

import 'support/app_harness.dart';
import 'support/fake_backend.dart';

Future<AppHarness> openMenu(WidgetTester tester, void Function(FakeBackend) seed) async {
  final app = AppHarness(tester);
  app.backend.addStaff('anna', 'waiter', '4711', displayName: 'Anna');
  seed(app.backend);
  await app.start();
  await app.login('anna', '4711');
  await tester.tap(find.text('Menu'));
  await tester.pumpAndSettle();
  return app;
}

void main() {
  testWidgets('shows active items as tiles with name and price', (tester) async {
    late int cola, tiramisu;
    await openMenu(tester, (b) {
      final drinks = b.addCategory('Drinks');
      cola = b.addItem(drinks, 'Cola', '4.50');
      tiramisu = b.addItem(drinks, 'Tiramisu', '9.00', active: false);
    });

    expect(find.byKey(Key('menu-tile-$cola')), findsOneWidget);
    expect(find.text('CHF 4.50'), findsOneWidget);
    expect(find.byKey(Key('menu-tile-$tiramisu')), findsNothing);
  });

  testWidgets('item without image shows the same neutral placeholder for every item',
      (tester) async {
    late int cola, pizza;
    await openMenu(tester, (b) {
      final c = b.addCategory('Mixed');
      cola = b.addItem(c, 'Cola', '4.50');
      pizza = b.addItem(c, 'Margherita', '18.00');
    });

    final colaPlaceholder = find.byKey(Key('placeholder-$cola'));
    expect(colaPlaceholder, findsOneWidget);
    for (final id in [cola, pizza]) {
      expect(
          find.descendant(
              of: find.byKey(Key('placeholder-$id')), matching: find.byIcon(Icons.image_outlined)),
          findsOneWidget);
    }
  });

  testWidgets('item with image loads it from the backend URL', (tester) async {
    await openMenu(tester, (b) {
      b.addItem(b.addCategory('Pizzas'), 'Margherita', '18.00',
          imageUrl: '/images/abc.webp');
    });

    final image = tester.widget<Image>(find.byType(Image));
    expect((image.image as NetworkImage).url, 'http://backend/images/abc.webp');
  });

  testWidgets('tiles carry no type badge', (tester) async {
    // Spec menu-catalog, "No type badge".
    await openMenu(tester, (b) {
      final c = b.addCategory('Mixed');
      b.addItem(c, 'Cola', '4.50');
      b.addItem(c, 'Margherita', '18.00');
    });

    for (final icon in [Icons.local_bar, Icons.restaurant, Icons.spa]) {
      expect(find.byIcon(icon), findsNothing);
    }
  });

  testWidgets('the tile border has the colour of the category, also when filtered', (tester) async {
    // Spec menu-catalog, "Border colour per category".
    late int pizzas, cola, fanta, pizza;
    await openMenu(tester, (b) {
      final drinks = b.addCategory('Soft drinks');
      pizzas = b.addCategory('Pizza');
      cola = b.addItem(drinks, 'Cola', '4.50');
      fanta = b.addItem(drinks, 'Fanta', '4.50');
      pizza = b.addItem(pizzas, 'Margherita', '18.00');
    });

    Color borderOf(int id) =>
        ((tester.widget<Card>(find.byKey(Key('menu-tile-$id'))).shape as RoundedRectangleBorder).side).color;
    expect(borderOf(cola), borderOf(fanta));
    expect(borderOf(pizza), isNot(borderOf(cola)));
    final pizzaColor = borderOf(pizza);

    await tester.tap(find.byKey(Key('category-chip-$pizzas')));
    await tester.pumpAndSettle();
    expect(borderOf(pizza), pizzaColor);
  });

  testWidgets('category filter shows only that category', (tester) async {
    late int pizzas, cola, pizza;
    await openMenu(tester, (b) {
      final drinks = b.addCategory('Drinks');
      pizzas = b.addCategory('Pizzas');
      cola = b.addItem(drinks, 'Cola', '4.50');
      pizza = b.addItem(pizzas, 'Margherita', '18.00');
    });

    await tester.tap(find.byKey(Key('category-chip-$pizzas')));
    await tester.pumpAndSettle();
    expect(find.byKey(Key('menu-tile-$pizza')), findsOneWidget);
    expect(find.byKey(Key('menu-tile-$cola')), findsNothing);

    await tester.tap(find.byKey(const Key('category-chip-all')));
    await tester.pumpAndSettle();
    expect(find.byKey(Key('menu-tile-$cola')), findsOneWidget);
  });

  test('unchanged menu is served from the local copy after a 304', () async {
    final backend = FakeBackend()..addStaff('anna', 'waiter', '4711');
    backend.addItem(backend.addCategory('Drinks'), 'Cola', '4.50');
    backend.sessions['t'] = backend.staff.first;
    final api = MenuApi(ApiClient(
        baseUrl: 'http://backend',
        tokenStore: InMemoryTokenStore()..token = 't',
        httpClient: backend.client));

    final first = await api.load();
    final second = await api.load();
    expect(second, same(first));

    backend.addItem(backend.categories.first['id'] as int, 'Beer', '6.00');
    final third = await api.load();
    expect(third.first.items.map((i) => i.name), ['Cola', 'Beer']);
  });

  testWidgets('a service tile shows its duration and the neutral placeholder', (
    tester,
  ) async {
    late int facial;
    final app = AppHarness(tester);
    app.backend.addStaff('anna', 'waiter', '4711', displayName: 'Anna');
    app.backend.salon.useSalon();
    facial = app.backend.addItem(
      app.backend.addCategory('Face'),
      'Facial',
      '120.00',
      durationMin: 60,
    );
    await app.start();
    await app.login('anna', '4711');
    await tester.tap(
      find.descendant(
        of: find.byType(NavigationRail),
        matching: find.text('Services'),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('CHF 120.00 · 60 min'), findsOneWidget);
    final placeholder = find.byKey(Key('placeholder-$facial'));
    expect(
      find.descendant(
        of: placeholder,
        matching: find.byIcon(Icons.image_outlined),
      ),
      findsOneWidget,
    );
  });
}
