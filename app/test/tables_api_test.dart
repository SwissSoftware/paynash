import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:paynesh_pos/admin/tables_api.dart';
import 'package:paynesh_pos/api/api_client.dart';
import 'package:paynesh_pos/auth/token_store.dart';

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

  test('deleting several tables sends their ids in one request', () async {
    final requests = <http.Request>[];
    final api = TablesApi(ApiClient(
      baseUrl: 'http://backend',
      tokenStore: InMemoryTokenStore()..token = 't',
      httpClient: MockClient((r) async {
        requests.add(r);
        return http.Response('', 204);
      }),
    ));

    await api.deleteMany([3, 7, 12]);

    expect(requests, hasLength(1));
    expect(requests.single.method, 'POST');
    expect(requests.single.url.path, '/admin/tables/delete');
    expect(jsonDecode(requests.single.body), {'ids': [3, 7, 12]});
  });
}
