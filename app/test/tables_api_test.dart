import 'package:flutter_test/flutter_test.dart';
import 'package:paynash_pos/admin/tables_api.dart';

void main() {
  test('tables with and without a group parse', () {
    final grouped = TableData.fromJson({'id': 1, 'number': '12', 'name': 'Window', 'groupId': 7});
    final ungrouped = TableData.fromJson({'id': 2, 'number': 'T1', 'name': null, 'groupId': null});
    final older = TableData.fromJson({'id': 3, 'number': '5'});

    expect(grouped.groupId, 7);
    expect(grouped.name, 'Window');
    expect(ungrouped.groupId, isNull);
    expect(older.groupId, isNull);
  });

  test('groups parse', () {
    final group = TableGroupData.fromJson({'id': 7, 'name': 'Row 1'});

    expect(group.id, 7);
    expect(group.name, 'Row 1');
  });
}
