import 'package:flutter_inappwebview/flutter_inappwebview.dart';
import 'package:url_launcher/url_launcher.dart';

/// 결제(이니시스) 등 비-http(s) 스킴(intent://, 카드/은행/간편결제 앱의 커스텀 스킴, tel: 등)을
/// OS로 넘겨서 해당 앱을 실행시키는 공용 로직.
///
/// manual.inicis.com/pay/pro.html의 "(WebView) 앱 연동 참고사항" 기준 — shouldOverrideUrlLoading
/// 안에서 URL별로 분기 처리하고, 앱이 없으면(ActivityNotFoundException 상당) 무시함(마켓 이동은
/// url_launcher가 처리할 수 있는 범위 밖이라 여기서는 launchUrl 실패 시 그냥 무시 — 카드사 웹뷰
/// 화면 자체에 마켓 이동 유도 UI가 보통 포함돼 있음).
///
/// 결제 팝업(window.open으로 뜨는 창) 안에서도 카드/은행 앱 전환이 일어나므로, 메인 웹뷰와 팝업
/// 웹뷰 양쪽에서 동일하게 써야 함(webview_screen.dart, payment_popup_screen.dart).
Future<NavigationActionPolicy> handleNonHttpUrlScheme(WebUri? uri) async {
  if (uri == null) return NavigationActionPolicy.CANCEL;

  if (uri.scheme == 'http' || uri.scheme == 'https') {
    return NavigationActionPolicy.ALLOW;
  }

  if (await canLaunchUrl(uri)) {
    await launchUrl(uri, mode: LaunchMode.externalApplication);
  }
  return NavigationActionPolicy.CANCEL;
}
