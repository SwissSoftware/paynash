import 'package:shared_preferences/shared_preferences.dart';

/// The favorite table group of one user, stored on this device (change
/// add-table-groups, design D4). Each waiter has their own phone, so device
/// storage is enough; keying by user id keeps favorites apart when someone
/// logs in on a colleague's phone.
class TableGroupPrefs {
  TableGroupPrefs(this.userId);

  final int userId;

  String get _key => 'favoriteTableGroup.$userId';

  /// The stored favorite group id, or null without one.
  Future<int?> loadFavorite() async => (await SharedPreferences.getInstance()).getInt(_key);

  Future<void> saveFavorite(int groupId) async =>
      (await SharedPreferences.getInstance()).setInt(_key, groupId);
}
