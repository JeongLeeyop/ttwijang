import 'dart:collection';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_inappwebview/flutter_inappwebview.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:sign_in_with_apple/sign_in_with_apple.dart';

import '../config/app_config.dart';
import '../services/push_notification_service.dart';
import '../utils/webview_url_scheme_handler.dart';
import 'payment_popup_screen.dart';

const _jwtStorageKey = 'jwttoken';
const _refreshTokenStorageKey = 'refreshToken';

/// Single-screen WebView shell for the ttwijang web client.
///
/// Owns the WebView instance, pull-to-refresh, main-frame error/retry UI,
/// and the "press back twice on the home page to exit" gesture.
class WebViewScreen extends StatefulWidget {
  const WebViewScreen({super.key});

  @override
  State<WebViewScreen> createState() => _WebViewScreenState();
}

class _WebViewScreenState extends State<WebViewScreen> {
  InAppWebViewController? _controller;
  PullToRefreshController? _pullToRefreshController;
  double _progress = 0;
  bool _hasError = false;
  Uri? _currentUri;
  DateTime? _lastBackPressAt;

  static const _secureStorage = FlutterSecureStorage();

  static final _settings = InAppWebViewSettings(
    javaScriptEnabled: true,
    domStorageEnabled: true,
    databaseEnabled: true,
    thirdPartyCookiesEnabled: true,
    sharedCookiesEnabled: true,
    cacheEnabled: true,
    clearCache: false,
    allowsBackForwardNavigationGestures: true,
    // Not setting supportZoom/displayZoomControls: the site's own HTML
    // already ships `user-scalable=no` in its viewport meta tag (see
    // client/CLAUDE.md). Forcing supportZoom:false here makes
    // flutter_inappwebview inject a *second* viewport meta tag via JS
    // instead of replacing the page's own, which broke the mobile layout
    // (wide elements got pushed off-screen) — confirmed by comparing
    // against plain Safari, which renders the page correctly.
    transparentBackground: false,
    mixedContentMode: MixedContentMode.MIXED_CONTENT_COMPATIBILITY_MODE,
    preferredContentMode: UserPreferredContentMode.MOBILE,
    // 이니시스 INIPayPro.requestPayment()가 window.open()으로 결제 팝업을 여는데, 이 두 설정이
    // 없으면 웹뷰 안에서 그 호출이 무시됨(manual.inicis.com/pay/pro.html 웹뷰 연동 참고사항 대응).
    javaScriptCanOpenWindowsAutomatically: true,
    supportMultipleWindows: true,
  );

  // 카드사 ACS 페이지가 User-Agent를 검증하므로 UA는 절대 건드리지 않고(문서 경고 사항), 대신
  // 이 스크립트로 "네이티브 앱 웹뷰 안에서 실행 중"임을 웹(client/src/utils/nativeApp.ts)에 알림 —
  // iOS 결제 시 P_RESERVED에 app_scheme을 실어 보낼지 판단하는 데 사용됨.
  //
  // iOS는 __TTWIJANG_NATIVE_APPLE__도 주입 — 웹(index.vue)이 이 값을 보고 Apple 로그인을
  // 웹 리다이렉트 대신 네이티브 창(_handleAppleSignIn)으로 띄움(App Store 심사 4.8 대응).
  static final List<UserScript> _initialUserScripts = [
    UserScript(
      source: Platform.isIOS
          ? "window.__TTWIJANG_APP__ = true; window.__TTWIJANG_NATIVE_APPLE__ = true;"
          : "window.__TTWIJANG_APP__ = true;",
      injectionTime: UserScriptInjectionTime.AT_DOCUMENT_START,
    ),
  ];

  @override
  void initState() {
    super.initState();
    _pullToRefreshController = PullToRefreshController(
      settings: PullToRefreshSettings(color: const Color(0xFF061DA1)),
      onRefresh: () async {
        await _controller?.reload();
      },
    );
    _initPush();
  }

  Future<void> _initPush() async {
    final push = PushNotificationService.instance;
    push.onNotificationTap = _navigateToActionUrl;
    await push.initialize();
    push.listenTokenRefresh(_sendFcmTokenToWeb);
    final token = await push.getToken();
    if (token != null) {
      await _sendFcmTokenToWeb(token);
    }
  }

  /// 웹(Vue) 앱의 nativeBridge.ts가 듣고 있는 CustomEvent로 FCM 토큰을 전달.
  /// 로그인 여부 판단과 백엔드 등록 API 호출은 전부 웹 쪽(client/src/utils/nativeBridge.ts)에서 처리함.
  Future<void> _sendFcmTokenToWeb(String token) async {
    final encoded = jsonEncode(token);
    await _controller?.evaluateJavascript(
      source:
          "window.dispatchEvent(new CustomEvent('nativeFcmToken', { detail: $encoded }));",
    );
  }

  /// 알림 탭 시 actionUrl(예: /match-detail/{uid}?type=match)로 웹뷰 이동.
  void _navigateToActionUrl(String actionUrl) {
    final uri = Uri.tryParse(AppConfig.baseUrl)?.replace(
      path: Uri.tryParse(actionUrl)?.path,
      query: Uri.tryParse(actionUrl)?.query,
    );
    if (uri == null) return;
    _controller?.loadUrl(urlRequest: URLRequest(url: WebUri(uri.toString())));
  }

  /// 웹에서 `flutter_inappwebview.callHandler('appleSignIn')`으로 호출.
  /// 성공 시 {idToken, code}를 돌려주고, 웹이 그대로 /oauth/apple/login에 넘김(웹 로그인과 같은 경로).
  /// 사용자가 취소하면 {canceled: true}, 그 밖의 실패는 {error}.
  Future<Map<String, dynamic>> _handleAppleSignIn() async {
    try {
      final credential = await SignInWithApple.getAppleIDCredential(scopes: []);
      return {
        'idToken': credential.identityToken,
        'code': credential.authorizationCode,
      };
    } on SignInWithAppleAuthorizationException catch (e) {
      if (e.code == AuthorizationErrorCode.canceled) return {'canceled': true};
      return {'error': e.message};
    } catch (e) {
      return {'error': e.toString()};
    }
  }

  Future<bool> _handleBackPress() async {
    final controller = _controller;
    if (controller != null && await controller.canGoBack()) {
      await controller.goBack();
      return false;
    }

    if (!AppConfig.isHomeUri(_currentUri)) {
      // Not on the home page and no further WebView history: send the user
      // home instead of exiting immediately.
      await controller?.loadUrl(
        urlRequest: URLRequest(url: WebUri(AppConfig.baseUrl)),
      );
      return false;
    }

    final now = DateTime.now();
    final last = _lastBackPressAt;
    if (last != null && now.difference(last) < const Duration(seconds: 2)) {
      return true; // second press within window: allow exit
    }

    _lastBackPressAt = now;
    if (mounted) {
      ScaffoldMessenger.of(context).clearSnackBars();
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('한번 더 누르면 종료됩니다'),
          duration: Duration(seconds: 2),
        ),
      );
    }
    return false;
  }

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, result) async {
        if (didPop) return;
        final shouldExit = await _handleBackPress();
        if (shouldExit) {
          SystemNavigator.pop();
        }
      },
      child: Scaffold(
        body: SafeArea(
          child: Stack(
            children: [
              Positioned.fill(
                child: InAppWebView(
                  initialUrlRequest: URLRequest(url: WebUri(AppConfig.baseUrl)),
                  initialSettings: _settings,
                  initialUserScripts: UnmodifiableListView(_initialUserScripts),
                  pullToRefreshController: _pullToRefreshController,
                  onWebViewCreated: (controller) {
                    _controller = controller;
                    controller.addJavaScriptHandler(
                      handlerName: 'appleSignIn',
                      callback: (_) => _handleAppleSignIn(),
                    );
                  },
                  onLoadStart: (controller, uri) {
                    setState(() {
                      _hasError = false;
                      _currentUri = uri;
                    });
                  },
                  onLoadStop: (controller, uri) async {
                    _currentUri = uri;
                    await _pullToRefreshController?.endRefreshing();
                    // 새 페이지가 로드되면 nativeBridge.ts의 리스너도 새로 등록되므로 다시 전달.
                    final token = await PushNotificationService.instance.getToken();
                    if (token != null) {
                      await _sendFcmTokenToWeb(token);
                    }
                  },
                  onProgressChanged: (controller, progress) {
                    setState(() => _progress = progress / 100);
                    if (progress == 100) {
                      _pullToRefreshController?.endRefreshing();
                    }
                  },
                  onReceivedError: (controller, request, error) {
                    if (request.isForMainFrame != true) return;
                    setState(() => _hasError = true);
                    _pullToRefreshController?.endRefreshing();
                  },
                  shouldOverrideUrlLoading: (controller, action) =>
                      handleNonHttpUrlScheme(controller, action.request.url),
                  onCreateWindow: (controller, createWindowAction) async {
                    // window.open으로 뜨는 창을 새 라우트의 웹뷰로 띄움(windowId로 바인딩되어
                    // window.opener가 이 메인 웹뷰를 가리키게 됨).
                    //
                    // 이니시스 결제창 자체는 P_DEVICE_TYPE=MOBILE이라 전체 페이지 이동으로 떠서
                    // 이 경로를 안 타지만, 카드사 인증(ACS) 페이지 등이 별도 창을 여는 경우가
                    // 있어 안전장치로 유지함. 이게 없으면 그런 창이 그냥 안 뜸.
                    Navigator.of(context).push(
                      MaterialPageRoute(
                        builder: (_) => PaymentPopupScreen(
                          windowId: createWindowAction.windowId,
                        ),
                        fullscreenDialog: true,
                      ),
                    );
                    return true;
                  },
                ),
              ),
              if (_progress < 1 && !_hasError)
                Align(
                  alignment: Alignment.topCenter,
                  child: LinearProgressIndicator(
                    value: _progress,
                    minHeight: 2,
                    backgroundColor: Colors.transparent,
                    color: const Color(0xFF061DA1),
                  ),
                ),
              if (_hasError) _RetryView(onRetry: () => _controller?.reload()),
            ],
          ),
        ),
      ),
    );
  }
}

class _RetryView extends StatelessWidget {
  const _RetryView({required this.onRetry});

  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Container(
      color: Theme.of(context).scaffoldBackgroundColor,
      alignment: Alignment.center,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const Icon(Icons.wifi_off, size: 48, color: Colors.grey),
          const SizedBox(height: 16),
          const Text('네트워크 연결을 확인해주세요'),
          const SizedBox(height: 16),
          ElevatedButton(onPressed: onRetry, child: const Text('다시 시도')),
        ],
      ),
    );
  }
}
