import 'package:flutter/material.dart';
import 'package:flutter_inappwebview/flutter_inappwebview.dart';

import '../utils/webview_url_scheme_handler.dart';

/// 결제 과정에서 window.open()으로 열리는 창(카드사 인증 페이지 등)을 호스팅하는 화면.
///
/// 이니시스 결제창 본체는 P_DEVICE_TYPE=MOBILE이라 전체 페이지 이동으로 떠서 이 화면을 안 거치지만,
/// 카드사 ACS 페이지 등이 별도 창을 여는 경우가 있어 안전장치로 둠.
///
/// flutter_inappwebview는 windowId로 자식 웹뷰를 부모(window.opener)와 연결해줌 —
/// 서버(PaymentController.paymentResultHtml)가 내려주는 콜백 HTML의
/// `window.opener.location.href = url; window.close();`가 그대로 동작해서, 메인 화면을
/// 결제 결과 페이지로 이동시키고 이 화면은 window.close() 호출 시 onCloseWindow로 자동 닫힘.
///
/// 문법은 flutter_inappwebview 6.1.5 통합테스트로 확인함:
/// (패키지 캐시)/flutter_inappwebview-6.1.5/example/integration_test/in_app_webview/webview_windows.dart
class PaymentPopupScreen extends StatefulWidget {
  const PaymentPopupScreen({super.key, required this.windowId});

  final int windowId;

  @override
  State<PaymentPopupScreen> createState() => _PaymentPopupScreenState();
}

class _PaymentPopupScreenState extends State<PaymentPopupScreen> {
  double _progress = 0;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('결제'),
        leading: IconButton(
          icon: const Icon(Icons.close),
          onPressed: () => Navigator.of(context).maybePop(),
        ),
      ),
      body: SafeArea(
        child: Stack(
          children: [
            Positioned.fill(
              child: InAppWebView(
                windowId: widget.windowId,
                initialSettings: InAppWebViewSettings(
                  javaScriptEnabled: true,
                  domStorageEnabled: true,
                  databaseEnabled: true,
                  thirdPartyCookiesEnabled: true,
                  sharedCookiesEnabled: true,
                  mixedContentMode: MixedContentMode.MIXED_CONTENT_COMPATIBILITY_MODE,
                ),
                onProgressChanged: (controller, progress) {
                  setState(() => _progress = progress / 100);
                },
                shouldOverrideUrlLoading: (controller, action) =>
                    handleNonHttpUrlScheme(controller, action.request.url),
                onCloseWindow: (controller) {
                  if (mounted) Navigator.of(context).maybePop();
                },
              ),
            ),
            if (_progress < 1)
              Align(
                alignment: Alignment.topCenter,
                child: LinearProgressIndicator(
                  value: _progress,
                  minHeight: 2,
                  backgroundColor: Colors.transparent,
                  color: const Color(0xFF061DA1),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
