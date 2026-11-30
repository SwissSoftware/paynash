# Design

## Context

- Backend: `SettingsService.updateFeatures` and `updateTerms` pass `Template.CUSTOM` to `repository.updateFeaturesAndTerms(...)` whenever something changes; `applyTemplate` writes the chosen template and rejects `CUSTOM`. The `template` column defaults to `'custom'` (`V16__business_features.sql`).
- App: `settings_screen.dart` renders the template section as a `Wrap` of `OutlinedButton`s (Custom is hidden) plus the text "Current: <label>". Tapping a button confirms and calls `applyTemplate`.
- The app already uses `ChoiceChip` for selections (invoice status filter in `invoices_screen.dart`) and `SegmentedButton` for the role in the staff dialog.

## Goals / Non-Goals

**Goals:**
- Keep the stored template when features or terms change.
- Show the active template by marking it in the selection, in addition to the existing text.

**Non-Goals:**
- Tracking whether the installation deviates from its template (no "Salon (adjusted)" state, no new field).
- Migrating installations that already store `custom` to a guessed template.
- Changing the API shape or the database schema.

## Decisions

**D1: Pass the current template instead of `CUSTOM`.**
`updateFeatures` and `updateTerms` call `updateFeaturesAndTerms(..., current.template(), ...)`. This is the smallest change; the repository method stays as it is. Alternative: a dedicated repository method that only updates features or terms. Rejected, because it adds code without changing behaviour.

**D2: `custom` stays as the value for "no template applied".**
It remains in the enum, the check constraint, and the API, and `applyTemplate(CUSTOM)` stays rejected. Fresh installations and installations that were switched to Custom earlier keep showing "Current: Custom" with no chip marked until an admin applies a template. Alternative: remove `custom` and migrate existing rows by matching their feature sets to a template. Rejected: the match is ambiguous after manual changes, and the user asked to avoid guessing.

**D3: `ChoiceChip` for the template selection.**
Each non-Custom template becomes a `ChoiceChip` with `selected: _settings.template == template`. Keys stay `template-<name>`, so tests keep finding them. `onSelected` ignores the bool and always runs `_applyTemplate`, which keeps the confirmation dialog, so tapping the selected chip applies the template again. Alternative: `SegmentedButton`. Rejected: it suggests that a tap switches immediately and cannot be "re-selected", while applying a template overwrites features and terms and needs a confirmation each time. `ChoiceChip` also matches the existing invoice filter.

**D4: The "Current: …" text and its key stay.**
`settings-template-current` and the wording "Current: <label>" are unchanged. This also covers the Custom case, where no chip is marked.

## Risks / Trade-offs

- [The label "Salon" no longer guarantees the Salon feature set after manual changes] → Accepted by the user; the help text already says that features and terms can be adjusted afterwards, and the feature switches show the actual state.
- [Re-applying the selected template by accident resets features and terms] → The confirmation dialog stays for every tap, including the selected chip.
- [Clients or tests that expect `custom` after a change] → Only `SettingsControllerTest`, `settings_test.dart`, and the fake backend rely on it; they are updated in this change.

## Migration Plan

No data migration. Deploy backend and app together as usual; an older app against the new backend only sees the kept template in the text. Rollback restores the old behaviour; stored templates stay valid either way.
