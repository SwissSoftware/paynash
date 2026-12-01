import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';

import '../api/api_client.dart';

/// Why a business code could not be used (spec app-business-connection,
/// "Confirm the business before connecting").
class BusinessLookupError implements Exception {
  const BusinessLookupError(this.message);

  static const notFound = BusinessLookupError('Business code not found');
  static const notAvailable = BusinessLookupError(
    'This business is currently not available',
  );
  static const noConnection = BusinessLookupError(
    'No connection. Check the internet connection and try again.',
  );

  final String message;

  @override
  String toString() => message;
}

/// Lower-case code without surrounding spaces, or null if it cannot be a
/// business code (3 to 30 letters, digits or hyphens, starting with a letter).
String? normalizeBusinessCode(String input) {
  final code = input.trim().toLowerCase();
  return RegExp(r'^[a-z][a-z0-9-]{2,29}$').hasMatch(code) ? code : null;
}

/// Which installation the app talks to (change cloud-hosting, design D6).
///
/// A build with a fixed backend address (on-site apps, the web app) has no
/// business choice: [needsCode] is always false. A store build (with
/// `POS_CLOUD_DOMAIN` and without `API_BASE_URL`) asks for a business code,
/// remembers it, and points [api] at `https://<code>.<domain>/api`.
class BusinessController extends ChangeNotifier {
  /// A build connected to one fixed address.
  BusinessController.fixed(this.api)
    : chooses = false,
      baseUrlFor = null,
      probeUrl = null,
      _http = null;

  /// A store build that connects by business code. [baseUrlFor] and
  /// [probeUrl] are replaceable for tests; [probeUrl] answers whenever the
  /// internet and the hosting server are reachable, so a failed lookup can be
  /// told apart from a missing connection.
  BusinessController.byCode(
    this.api, {
    required String Function(String code) this.baseUrlFor,
    required Uri this.probeUrl,
    http.Client? httpClient,
  }) : chooses = true,
       _http = httpClient ?? http.Client();

  /// The controller for this build: by code when [cloudDomain] is set and no
  /// fixed address was given at build time.
  factory BusinessController.forBuild(
    ApiClient api, {
    required String cloudDomain,
    required bool hasFixedAddress,
  }) {
    if (hasFixedAddress || cloudDomain.isEmpty) {
      return BusinessController.fixed(api);
    }
    return BusinessController.byCode(
      api,
      baseUrlFor: (code) => 'https://$code.$cloudDomain/api',
      probeUrl: Uri.parse('https://$cloudDomain/health'),
    );
  }

  static const _codeKey = 'business_code';
  static const _nameKey = 'business_name';

  final ApiClient api;

  /// Whether this build lets the user choose the business.
  final bool chooses;

  /// Backend address of a business code; null in fixed builds.
  final String Function(String code)? baseUrlFor;

  /// Answers while the internet and the hosting server are reachable.
  final Uri? probeUrl;

  final http.Client? _http;

  String? code;
  String? name;

  /// True while a store build has no business yet.
  bool get needsCode => chooses && code == null;

  /// Loads the remembered business and points [api] at it.
  Future<void> restore() async {
    if (!chooses) return;
    final prefs = await SharedPreferences.getInstance();
    final stored = prefs.getString(_codeKey);
    if (stored != null) {
      code = stored;
      name = prefs.getString(_nameKey) ?? stored;
      api.baseUrl = baseUrlFor!(stored);
    }
    notifyListeners();
  }

  /// The business name for [input], to be confirmed by the user. Throws
  /// [BusinessLookupError]; nothing is saved.
  Future<String> lookup(String input) async {
    final normalized = normalizeBusinessCode(input);
    if (normalized == null) throw BusinessLookupError.notFound;
    final http.Response response;
    try {
      response = await _http!.get(
        Uri.parse('${baseUrlFor!(normalized)}/installation'),
        headers: const {'Accept': 'application/json'},
      );
    } catch (_) {
      // An unknown subdomain has no site, so it cannot be reached either.
      throw await _reachable()
          ? BusinessLookupError.notFound
          : BusinessLookupError.noConnection;
    }
    if (response.statusCode == 503) throw BusinessLookupError.notAvailable;
    if (response.statusCode != 200) throw BusinessLookupError.notFound;
    try {
      final json =
          jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>;
      final businessName = (json['businessName'] as String?)?.trim() ?? '';
      return businessName.isEmpty ? normalized : businessName;
    } catch (_) {
      throw BusinessLookupError.notFound;
    }
  }

  Future<bool> _reachable() async {
    try {
      final response = await _http!.get(probeUrl!);
      return response.statusCode < 500;
    } catch (_) {
      return false;
    }
  }

  /// Saves the confirmed business and points [api] at it.
  Future<void> choose(String input, String businessName) async {
    final normalized = normalizeBusinessCode(input)!;
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_codeKey, normalized);
    await prefs.setString(_nameKey, businessName);
    code = normalized;
    name = businessName;
    api.baseUrl = baseUrlFor!(normalized);
    notifyListeners();
  }

  /// Forgets the business, so the app asks for a code again. The caller ends
  /// the session first.
  Future<void> forget() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove(_codeKey);
    await prefs.remove(_nameKey);
    code = null;
    name = null;
    notifyListeners();
  }
}
