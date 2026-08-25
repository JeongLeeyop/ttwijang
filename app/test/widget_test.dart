import 'package:app/config/app_config.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('AppConfig.isHomeUri', () {
    test('true for the bare base URL', () {
      expect(AppConfig.isHomeUri(Uri.parse(AppConfig.baseUrl)), isTrue);
    });

    test('true for the base URL with a trailing slash', () {
      expect(AppConfig.isHomeUri(Uri.parse('${AppConfig.baseUrl}/')), isTrue);
    });

    test('false for a sub-page', () {
      expect(
        AppConfig.isHomeUri(Uri.parse('${AppConfig.baseUrl}/league')),
        isFalse,
      );
    });

    test('false for a different host', () {
      expect(AppConfig.isHomeUri(Uri.parse('https://kauth.kakao.com')), isFalse);
    });

    test('false for null', () {
      expect(AppConfig.isHomeUri(null), isFalse);
    });
  });
}
