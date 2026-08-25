/// Compile-time app configuration.
///
/// Override the target site for local development with:
///   flutter run --dart-define=BASE_URL=http://localhost:3000
class AppConfig {
  static const String baseUrl = String.fromEnvironment(
    'BASE_URL',
    defaultValue: 'https://ttwijang.kr',
  );

  static Uri get homeUri => Uri.parse(baseUrl);

  /// Whether [uri] points at the app's home page (used for the
  /// double-back-to-exit gesture).
  static bool isHomeUri(Uri? uri) {
    if (uri == null) return false;
    final home = homeUri;
    if (uri.host != home.host) return false;
    final path = uri.path;
    return path.isEmpty || path == '/';
  }
}
