# Proposal

## Why

In the settings, the active business template is only visible as "Current: Salon" in the help text; the four template buttons look identical, so admins cannot see which one is selected. In addition, any manual change to a feature or a term switches the template to Custom, so an admin who applies Salon and then switches on `tables` loses the information that the installation is a salon.

## What Changes

- The template buttons in the settings become selectable chips; the chip of the active template is marked as selected. The "Current: <template>" text stays.
- Tapping a chip, including the one already selected, still asks for confirmation and then applies the template again (resetting its features and terms).
- **BREAKING (behaviour)**: Switching a feature or renaming a term no longer changes the template. The template stays as last applied.
- `custom` keeps its place in the API and the database but now means "no template applied yet" (the default of a fresh installation, and the stored value of installations that were switched to Custom before this change). No chip is marked while the template is `custom`. There is no data migration.

## Capabilities

### New Capabilities

_None._

### Modified Capabilities

- `business-features`: The requirement "Business templates" changes. Adjusting features or terms keeps the applied template, the settings mark the active template, and Custom means that no template has been applied.

## Impact

- Backend: `SettingsService.updateFeatures` and `SettingsService.updateTerms` stop writing `Template.CUSTOM`; the Javadoc changes accordingly. `applyTemplate` still rejects `custom`. API shape (`GET /settings`, `template` field) is unchanged.
- Backend tests: `SettingsControllerTest` (`adminSwitchesFeaturesAndTheTemplateBecomesCustom`, `adjustingATemplateMakesItCustom`, `adminRenamesTerms`) expect the kept template instead of `custom`.
- App: `app/lib/settings/settings_screen.dart` (template section) uses `ChoiceChip`s with the active template selected.
- App tests: `app/test/settings_test.dart` ("keeps the template custom") and the fake backend `app/test/support/fake_salon.dart` (feature and term updates keep the template).
- Docs: `docs/salon-setup.md` may mention that adjusting features keeps the Salon template.
