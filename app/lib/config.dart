/// Backend base URL. Override at build/run time with
/// `--dart-define=API_BASE_URL=https://pos.local`.
const String apiBaseUrl = String.fromEnvironment(
  'API_BASE_URL',
  defaultValue: 'http://localhost:8081',
);

/// Whether `API_BASE_URL` was given at build time. Builds with a fixed address
/// (on-site apps, the web app) never ask for a business code.
const bool hasFixedApiBaseUrl = bool.hasEnvironment('API_BASE_URL');

/// Domain of the hosted installations, e.g. `paynesh.ch`. Store builds set it
/// with `--dart-define=POS_CLOUD_DOMAIN=...` and leave out `API_BASE_URL`; the
/// app then asks for a business code and connects to
/// `https://<code>.<domain>/api` (change cloud-hosting, design D6).
const String cloudDomain = String.fromEnvironment('POS_CLOUD_DOMAIN');
