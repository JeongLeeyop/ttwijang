import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter_inappwebview/flutter_inappwebview.dart';
import 'package:url_launcher/url_launcher.dart';

const _intentChannel = MethodChannel('kr.ttwijang.app/intent');

/// 앱 설치 페이지(스토어)는 웹뷰 안에서 열면 설치가 안 되므로 스토어 앱으로 넘김.
const _storeHosts = {
  'apps.apple.com',
  'itunes.apple.com',
  'play.google.com',
};

/// 결제(이니시스) 등 비-http(s) 스킴(intent://, 카드/은행/간편결제 앱의 커스텀 스킴, tel: 등)을
/// OS로 넘겨서 해당 앱을 실행시키는 공용 로직.
///
/// manual.inicis.com/pay/pro.html의 "(WebView) 앱 연동 참고사항" 기준:
/// - Android: intent:// 는 네이티브(MainActivity.launchIntentUrl)에서 Intent.parseUri로 실행하고,
///   앱이 없으면 browser_fallback_url을 이 웹뷰에서 열고(카카오 로그인), 그것도 없으면 패키지명으로
///   마켓 이동(이니시스). url_launcher는 intent:// 를 해석하지 못함.
/// - iOS: 커스텀 스킴은 바로 open 시도. canOpenURL은 LSApplicationQueriesSchemes에 없는 스킴
///   (itms-apps 등)을 false로 돌려주므로 사전 검사하지 않음.
///
/// 결제 팝업(window.open으로 뜨는 창) 안에서도 카드/은행 앱 전환이 일어나므로, 메인 웹뷰와 팝업
/// 웹뷰 양쪽에서 동일하게 써야 함(webview_screen.dart, payment_popup_screen.dart).
Future<NavigationActionPolicy> handleNonHttpUrlScheme(
  InAppWebViewController controller,
  WebUri? uri,
) async {
  if (uri == null) return NavigationActionPolicy.CANCEL;

  if (uri.scheme == 'http' || uri.scheme == 'https') {
    if (_storeHosts.contains(uri.host)) {
      await _launchExternal(uri);
      return NavigationActionPolicy.CANCEL;
    }
    return NavigationActionPolicy.ALLOW;
  }

  if (Platform.isAndroid && uri.scheme == 'intent') {
    try {
      final fallbackUrl =
          await _intentChannel.invokeMethod<String>('launchIntentUrl', uri.toString());
      if (fallbackUrl != null) {
        await controller.loadUrl(urlRequest: URLRequest(url: WebUri(fallbackUrl)));
      }
    } on PlatformException {
      // 무시 — 결제창 화면은 그대로 유지
    }
    return NavigationActionPolicy.CANCEL;
  }

  await _launchExternal(uri);
  return NavigationActionPolicy.CANCEL;
}

Future<void> _launchExternal(Uri uri) async {
  try {
    await launchUrl(uri, mode: LaunchMode.externalApplication);
  } on PlatformException {
    // 앱 미설치 등 — 무시
  }
}
