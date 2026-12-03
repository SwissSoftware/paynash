import 'package:flutter_test/flutter_test.dart';
import 'package:paynesh_pos/orders/table_group_prefs.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() {
  setUp(() => SharedPreferences.setMockInitialValues({}));

  test('without a stored favorite there is none', () async {
    expect(await TableGroupPrefs(1).loadFavorite(), isNull);
  });

  test('favorites of two users are stored separately', () async {
    await TableGroupPrefs(1).saveFavorite(10);
    await TableGroupPrefs(2).saveFavorite(20);

    expect(await TableGroupPrefs(1).loadFavorite(), 10);
    expect(await TableGroupPrefs(2).loadFavorite(), 20);
    final prefs = await SharedPreferences.getInstance();
    expect(prefs.getInt('favoriteTableGroup.1'), 10);
    expect(prefs.getInt('favoriteTableGroup.2'), 20);
  });

  test('saving again replaces the favorite', () async {
    await TableGroupPrefs(1).saveFavorite(10);
    await TableGroupPrefs(1).saveFavorite(11);

    expect(await TableGroupPrefs(1).loadFavorite(), 11);
  });
}
