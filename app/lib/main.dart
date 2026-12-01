import 'package:flutter/material.dart';

import 'api/api_client.dart';
import 'auth/business.dart';
import 'auth/business_code_screen.dart';
import 'auth/login_screen.dart';
import 'auth/session.dart';
import 'auth/token_store.dart';
import 'config.dart';
import 'home/home_shell.dart';
import 'net/site_trust.dart';
import 'station/station_devices.dart';

void main() {
  // The session restore below reads the token over a platform channel (secure storage on mobile).
  WidgetsFlutterBinding.ensureInitialized();
  installSiteTrust();
  final api = ApiClient(baseUrl: apiBaseUrl, tokenStore: TokenStore.forPlatform());
  final business = BusinessController.forBuild(
    api,
    cloudDomain: cloudDomain,
    hasFixedAddress: hasFixedApiBaseUrl,
  );
  final session = SessionController(api);
  // The business decides the backend address, so it is known before the session is restored.
  business.restore().then((_) => session.restore());
  runApp(
    PosApp(session: session, business: business, stationDevices: StationDevices.platform()),
  );
}

class PosApp extends StatelessWidget {
  const PosApp({super.key, required this.session, required this.stationDevices, this.business});

  final SessionController session;

  /// Which installation the app talks to; null for a build with a fixed
  /// address (spec app-business-connection).
  final BusinessController? business;

  /// Sound and keep-awake for the station screen; tests pass fakes.
  final StationDevices stationDevices;

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Paynash POS',
      theme: ThemeData(colorSchemeSeed: Colors.teal, useMaterial3: true),
      home: ListenableBuilder(
        listenable: Listenable.merge([session, business]),
        builder: (context, _) => switch (session.status) {
          _ when business?.needsCode ?? false =>
            BusinessCodeScreen(business: business!, session: session),
          SessionStatus.restoring =>
            const Scaffold(body: Center(child: CircularProgressIndicator())),
          SessionStatus.loggedOut => LoginScreen(session: session, business: business),
          SessionStatus.loggedIn => HomeShell(session: session, stationDevices: stationDevices),
        },
      ),
    );
  }
}
