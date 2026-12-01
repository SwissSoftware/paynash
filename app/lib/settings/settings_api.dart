import '../admin/menu_admin_api.dart' show PickedImage;
import '../api/api_client.dart';
import 'settings_models.dart';

class SettingsApi {
  SettingsApi(this.api);

  final ApiClient api;

  Future<AppSettings> load() async =>
      AppSettings.fromJson(await api.get('/settings') as Map<String, dynamic>);

  /// Saves the business details, the VAT setting, and the logo switches
  /// `logoOnReceipts` and `logoOnTickets` (admin).
  Future<AppSettings> save(Map<String, dynamic> details) async =>
      AppSettings.fromJson(await api.put('/admin/settings', details) as Map<String, dynamic>);

  /// Uploads or replaces the company logo (admin). A rejected file throws an
  /// [ApiError] with a `file` field error; the current logo stays.
  Future<AppSettings> uploadLogo(PickedImage image) async => AppSettings.fromJson(
    await api.upload('/admin/settings/logo', image.bytes, image.filename) as Map<String, dynamic>,
  );

  /// Removes the company logo for invoices and tickets created from now on.
  Future<AppSettings> removeLogo() async =>
      AppSettings.fromJson(await api.delete('/admin/settings/logo') as Map<String, dynamic>);

  /// The absolute URL of [path], e.g. the logo preview.
  String resolve(String path) => api.resolve(path);

  /// Switches features on and off (admin). The server rejects broken
  /// dependencies with 400; switching off keeps the data.
  Future<AppSettings> saveFeatures(Set<Feature> features) async => AppSettings.fromJson(
    await api.put('/admin/settings/features', {
      for (final f in Feature.values) f.key: features.contains(f),
    }) as Map<String, dynamic>,
  );

  /// Renames the three terms (admin).
  Future<AppSettings> saveTerms(Terms terms) async => AppSettings.fromJson(
    await api.put('/admin/settings/terms', terms.toJson()) as Map<String, dynamic>,
  );

  /// Sets features and terms from a template (admin).
  Future<AppSettings> applyTemplate(BusinessTemplate template) async => AppSettings.fromJson(
    await api.post('/admin/settings/template', {'template': template.name}) as Map<String, dynamic>,
  );
}
