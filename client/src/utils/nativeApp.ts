/**
 * 안드로이드/iOS 앱(Flutter WebView 셸) 안에서 실행 중인지 판별.
 * webview_screen.dart가 initialUserScripts로 문서 시작 시점에 window.__TTWIJANG_APP__ = true를
 * 주입함 — User-Agent는 카드사 ACS 페이지가 검증하므로 건드리지 않고(payment/CLAUDE.md 참고)
 * 이 방식으로 감지함.
 */
export function isNativeApp(): boolean {
  return (window as any).__TTWIJANG_APP__ === true;
}

/**
 * 우리 앱의 커스텀 URL 스킴 — app/ios/Runner/Info.plist의 CFBundleURLTypes에 등록돼 있음.
 * iOS 카드/은행 앱카드 결제 후 우리 앱으로 복귀시키는 데 P_RESERVED로 이니시스에 전달함
 * (manual.inicis.com/pay/pro.html 웹뷰 연동 참고사항, iOS 전용).
 */
export const APP_SCHEME = 'ttwijang';

/** iOS 여부 — User-Agent는 건드리지 않으므로 표준 판별식 그대로 사용 가능 */
export function isIOS(): boolean {
  return /iPhone|iPad|iPod/i.test(navigator.userAgent);
}
