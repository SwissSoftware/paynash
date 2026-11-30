# Tasks

## 1. Backend: keep the template on adjustments

- [x] 1.1 In `SettingsService.updateFeatures` and `updateTerms`, pass `current.template()` instead of `Template.CUSTOM` to `updateFeaturesAndTerms` and update the Javadoc ("Any change marks the template as CUSTOM") to say that the template is kept (design D1); verify by compiling with `./mvnw -q compile` in `backend/`
- [x] 1.2 Update `SettingsControllerTest`: `adminSwitchesFeaturesAndTheTemplateBecomesCustom` expects the template from before the change and is renamed accordingly, `adjustingATemplateMakesItCustom` expects `salon` (spec scenario "Adjust a template"), `adminRenamesTerms` applies Salon first and expects `salon` afterwards (scenario "Rename a term after applying a template"); add a test that applies Salon, switches on `tables`, applies Salon again, and expects `tables` off with template `salon` (scenario "Apply the active template again"); keep the test that rejects `custom`. Verify with `./mvnw -q test -Dtest=SettingsControllerTest,FeatureSwitchTest`

## 2. App: mark the active template

- [x] 2.1 In `app/test/support/fake_salon.dart`, stop setting `'template': 'custom'` on feature and term updates, so the fake mirrors the backend; verify `flutter test test/settings_test.dart` still compiles and runs
- [x] 2.2 In `app/lib/settings/settings_screen.dart`, replace the template `OutlinedButton`s with `ChoiceChip`s (`selected: _settings.template == template`, keys `template-<name>` unchanged, `onSelected` always calls `_applyTemplate` so the confirmation dialog stays, disabled while `_busy`); keep the "Current: <label>" text and its key (design D3, D4); verify visually that the Salon chip shows as selected after applying Salon
- [x] 2.3 Update and extend `app/test/settings_test.dart`: rename "switching a feature off asks first and keeps the template custom" to expect the template from before the switch; add tests that the chip of the active template is selected and the others are not, that applying another template moves the selection, that tapping the selected chip asks for confirmation and applies it again, and that with template `custom` the text reads "Current: Custom" and no chip is selected (spec "Active template is visible"); verify with `flutter test test/settings_test.dart` in `app/`

## 3. Docs and integration

- [x] 3.1 In `docs/salon-setup.md`, add to the paragraph about adjusting single features that the template stays Salon and that tapping Salon again resets features and terms; verify the paragraph matches the spec scenarios "Adjust a template" and "Apply the active template again"
- [x] 3.2 Run the full suites (`./mvnw -q test` in `backend/`, `flutter test` and `flutter analyze` in `app/`) and verify all pass; then run `openspec validate keep-template-after-adjustments --strict` and verify it passes
