import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// Helpers for the table picker sheet on the order screen (change
/// add-table-groups, design D9).

Finder tableSheet() => find.byKey(const Key('table-sheet'));

Finder tableLine() => find.byKey(const Key('table-line'));

/// The text of the table line, e.g. "Table 3 · Row 2" or "Choose table".
String tableLineLabel(WidgetTester tester) =>
    tester.widget<Text>(find.byKey(const Key('table-line-label'))).data!;

bool pickerOpen() => tableSheet().evaluate().isNotEmpty;

/// Opens the picker from the table line, unless it is open already.
Future<void> openPicker(WidgetTester tester) async {
  await tester.pumpAndSettle();
  if (pickerOpen()) return;
  await tester.tap(tableLine());
  await tester.pumpAndSettle();
}

/// Closes the picker by tapping outside of it, if it is open.
Future<void> closePicker(WidgetTester tester) async {
  await tester.pumpAndSettle();
  if (!pickerOpen()) return;
  await tester.tapAt(const Offset(5, 5));
  await tester.pumpAndSettle();
}

/// Types [table] in the picker and confirms it, which closes the picker when
/// the label is valid.
Future<void> enterTable(WidgetTester tester, String table) async {
  await openPicker(tester);
  await tester.enterText(find.byKey(const Key('table-input')), table);
  await tester.testTextInput.receiveAction(TextInputAction.done);
  await tester.pumpAndSettle();
}

/// The text in the picker's table field; opens the picker to read it.
Future<String> tableFieldText(WidgetTester tester) async {
  await openPicker(tester);
  return tester.widget<TextField>(find.byKey(const Key('table-input'))).controller!.text;
}
