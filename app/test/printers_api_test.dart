import 'package:flutter_test/flutter_test.dart';
import 'package:paynash_pos/admin/printers_api.dart';

void main() {
  test('found printers with and without a configured printer and hint parse', () {
    final ready = FoundPrinter.fromJson({
      'address': '192.168.1.115',
      'state': 'READY',
      'hint': null,
      'configuredPrinter': null,
    });
    final other = FoundPrinter.fromJson({
      'address': '192.168.1.116',
      'state': 'READY',
      'hint': 'The device ID is not local_printer',
    });
    final off = FoundPrinter.fromJson({'address': '192.168.1.77', 'state': 'EPOS_OFF'});
    final bar = FoundPrinter.fromJson({
      'address': '192.168.1.50',
      'state': 'READY',
      'configuredPrinter': {'id': 3, 'name': 'Bar'},
    });

    expect((ready.ready, ready.hint, ready.configured), (true, null, false));
    expect(other.hint, 'The device ID is not local_printer');
    expect((off.ready, off.configured), (false, false));
    expect((bar.configured, bar.configuredId, bar.configuredName), (true, 3, 'Bar'));
  });
}
