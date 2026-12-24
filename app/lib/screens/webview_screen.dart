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
  double _pullProgress = 0;
  bool _isPullRefreshing = false;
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
    // iOS: 웹뷰를 홈 인디케이터 영역까지 그리고(아래 SafeArea bottom:false), 웹이 그 높이만큼
    // 하단바에 여백을 주게 한다(client style.css의 --sab = env(safe-area-inset-bottom)).
    // 이게 없으면 하단바 밑에 빈 띠가 생겨 하단바가 떠 보였다(2026-12-07).
    // 웹 index.html의 viewport는 건드리지 않고 앱에서만 viewport-fit=cover를 덧붙인다.
    if (Platform.isIOS)
      UserScript(
        source: _viewportFitCoverScript,
        injectionTime: UserScriptInjectionTime.AT_DOCUMENT_END,
      ),
    UserScript(
      source: Platform.isIOS
          ? "window.__TTWIJANG_APP__ = true; window.__TTWIJANG_NATIVE_APPLE__ = true;"
          : "window.__TTWIJANG_APP__ = true;",
      injectionTime: UserScriptInjectionTime.AT_DOCUMENT_START,
    ),
    UserScript(
      source: _pullToRefreshScript,
      injectionTime: UserScriptInjectionTime.AT_DOCUMENT_START,
    ),
  ];

  static const String _viewportFitCoverScript = r"""
(function () {
  var m = document.querySelector('meta[name="viewport"]');
  if (!m) return;
  var c = m.getAttribute('content') || '';
  if (c.indexOf('viewport-fit') === -1) m.setAttribute('content', c + ',viewport-fit=cover');
})();
""";

  /// 진짜 네트워크 문제일 때만 '네트워크 연결을 확인해주세요' 화면을 띄운다.
  /// iOS에서 뒤로 가기(스와이프·버튼) 중 이전 로드가 취소되면 CANCELLED나
  /// 'Frame load interrupted'(UNKNOWN)가 메인 프레임 오류로 들어와서, 멀쩡한데도 오류 화면이
  /// 뜨고, SPA 안의 뒤로 가기는 페이지를 새로 읽지 않아 그 화면이 계속 남았다(2026-12-07).
  static final Set<WebResourceErrorType> _networkErrorTypes = {
    WebResourceErrorType.HOST_LOOKUP,
    WebResourceErrorType.CANNOT_CONNECT_TO_HOST,
    WebResourceErrorType.TIMEOUT,
    WebResourceErrorType.NETWORK_CONNECTION_LOST,
    WebResourceErrorType.NOT_CONNECTED_TO_INTERNET,
    WebResourceErrorType.CANNOT_LOAD_FROM_NETWORK,
    WebResourceErrorType.SERVER_UNREACHABLE,
    WebResourceErrorType.CONNECTION_ABORTED,
    WebResourceErrorType.INTERNATIONAL_ROAMING_OFF,
    WebResourceErrorType.DATA_NOT_ALLOWED,
    WebResourceErrorType.CALL_IS_ACTIVE,
    WebResourceErrorType.SECURE_CONNECTION_FAILED,
    WebResourceErrorType.FAILED_SSL_HANDSHAKE,
    WebResourceErrorType.IO,
  };

  /// 당겨서 새로고침 — 제스처 판정은 웹(JS)에서, 표시·새로고침은 Flutter에서 한다.
  ///
  /// 네이티브 PullToRefreshController를 쓰지 않는 이유: 웹 화면이 100vh로 고정되고 내부 컨테이너만
  /// 스크롤되는 구조라 웹뷰 자체 스크롤 위치가 항상 0이다. 그래서 iOS에서는 아예 동작하지 않았고,
  /// 안드로이드에서는 목록을 위로 스크롤하기만 해도 새로고침이 걸렸다. 여기서는 손가락이 닿은 요소의
  /// 스크롤 가능한 조상이 전부 맨 위일 때만 당김으로 인정한다. 모달/드롭다운 안에서는 동작하지 않음.
  static const String _pullToRefreshScript = r"""
(function () {
  if (window.__ttwPullToRefresh) return;
  window.__ttwPullToRefresh = true;
  var THRESHOLD = 80;
  var BLOCK = '.el-dialog__wrapper, .el-drawer__wrapper, .el-message-box__wrapper, [role="dialog"], .el-select-dropdown, .el-picker-panel, .el-popper';
  var startX = 0, startY = null, locked = null, lastSent = -1;
  function send(phase, progress) {
    if (!window.flutter_inappwebview || !window.flutter_inappwebview.callHandler) return;
    window.flutter_inappwebview.callHandler('pullToRefresh', phase, progress);
  }
  function atTop(el) {
    for (; el && el !== document.documentElement; el = el.parentElement) {
      if (el.closest && el.closest(BLOCK)) return false;
      var st = window.getComputedStyle(el);
      if ((st.overflowY === 'auto' || st.overflowY === 'scroll') && el.scrollHeight > el.clientHeight && el.scrollTop > 0) return false;
    }
    return (window.scrollY || document.documentElement.scrollTop || 0) <= 0;
  }
  function reset() {
    if (startY !== null && lastSent > 0) send('cancel', 0);
    startY = null; locked = null; lastSent = -1;
  }
  document.addEventListener('touchstart', function (e) {
    if (e.touches.length !== 1 || !atTop(e.target)) { startY = null; return; }
    startX = e.touches[0].clientX; startY = e.touches[0].clientY; locked = null; lastSent = -1;
  }, { passive: true });
  document.addEventListener('touchmove', function (e) {
    if (startY === null) return;
    var dx = e.touches[0].clientX - startX, dy = e.touches[0].clientY - startY;
    if (locked === null && (Math.abs(dx) > 10 || Math.abs(dy) > 10)) {
      locked = Math.abs(dy) > Math.abs(dx) * 1.5 && dy > 0 ? 'down' : 'other';
    }
    if (locked === 'other') { reset(); return; }
    if (locked !== 'down') return;
    var p = Math.max(0, Math.min(dy / THRESHOLD, 1.5));
    if (Math.abs(p - lastSent) >= 0.05) { lastSent = p; send('move', p); }
  }, { passive: true });
  document.addEventListener('touchend', function () {
    if (startY !== null && locked === 'down') send(lastSent >= 1 ? 'release' : 'cancel', lastSent);
    startY = null; locked = null; lastSent = -1;
  }, { passive: true });
  document.addEventListener('touchcancel', reset, { passive: true });
})();
""";

  @override
  void initState() {
    super.initState();
    _initPush();
  }

  void _onPullToRefresh(List<dynamic> args) {
    final phase = args.isNotEmpty ? args[0] as String? : null;
    final progress = args.length > 1 ? (args[1] as num?)?.toDouble() ?? 0 : 0.0;
    if (_isPullRefreshing || !mounted) return;
    switch (phase) {
      case 'move':
        setState(() => _pullProgress = progress);
        break;
      case 'release':
        setState(() {
          _pullProgress = 1;
          _isPullRefreshing = true;
        });
        _controller?.reload();
        break;
      default:
        setState(() => _pullProgress = 0);
    }
  }

  void _endPullRefresh() {
    if (!_isPullRefreshing && _pullProgress == 0) return;
    setState(() {
      _isPullRefreshing = false;
      _pullProgress = 0;
    });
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
    // 오류 화면이 떠 있으면 먼저 걷어낸다 — 웹 안의 뒤로 가기는 onLoadStart가 안 와서 안 사라졌다.
    if (_hasError && mounted) setState(() => _hasError = false);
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
          // iOS는 홈 인디케이터 영역까지 웹뷰를 그린다(여백은 웹이 --sab로 처리). 위 _viewportFitCoverScript 참고.
          bottom: !Platform.isIOS,
          child: Stack(
            children: [
              Positioned.fill(
                child: InAppWebView(
                  initialUrlRequest: URLRequest(url: WebUri(AppConfig.baseUrl)),
                  initialSettings: _settings,
                  initialUserScripts: UnmodifiableListView(_initialUserScripts),
                  onWebViewCreated: (controller) {
                    _controller = controller;
                    controller.addJavaScriptHandler(
                      handlerName: 'appleSignIn',
                      callback: (_) => _handleAppleSignIn(),
                    );
                    controller.addJavaScriptHandler(
                      handlerName: 'pullToRefresh',
                      callback: _onPullToRefresh,
                    );
                  },
                  onLoadStart: (controller, uri) {
                    setState(() {
                      _hasError = false;
                      _currentUri = uri;
                    });
                  },
                  onUpdateVisitedHistory: (controller, uri, isReload) {
                    // 웹(SPA) 안에서 화면이 바뀌면 페이지가 정상이라는 뜻 — 남은 오류 화면을 걷어낸다.
                    _currentUri = uri;
                    if (_hasError && mounted) setState(() => _hasError = false);
                  },
                  onLoadStop: (controller, uri) async {
                    _currentUri = uri;
                    _endPullRefresh();
                    // 새 페이지가 로드되면 nativeBridge.ts의 리스너도 새로 등록되므로 다시 전달.
                    final token = await PushNotificationService.instance.getToken();
                    if (token != null) {
                      await _sendFcmTokenToWeb(token);
                    }
                  },
                  onProgressChanged: (controller, progress) {
                    setState(() => _progress = progress / 100);
                    if (progress == 100) _endPullRefresh();
                  },
                  onReceivedError: (controller, request, error) {
                    if (request.isForMainFrame != true) return;
                    if (!_networkErrorTypes.contains(error.type)) {
                      debugPrint('[webview] 무시한 오류 ${error.type}: ${error.description}');
                      _endPullRefresh();
                      return;
                    }
                    setState(() => _hasError = true);
                    _endPullRefresh();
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
              if (_pullProgress > 0 || _isPullRefreshing)
                _PullIndicator(
                  progress: _pullProgress,
                  refreshing: _isPullRefreshing,
                ),
              if (_hasError) _RetryView(onRetry: () => _controller?.reload()),
            ],
          ),
        ),
      ),
    );
  }
}

/// 당겨서 새로고침 표시 — 당긴 만큼 내려오며 원이 차고, 기준을 넘겨 놓으면 회전한다.
class _PullIndicator extends StatelessWidget {
  const _PullIndicator({required this.progress, required this.refreshing});

  final double progress;
  final bool refreshing;

  @override
  Widget build(BuildContext context) {
    final p = progress.clamp(0.0, 1.0);
    return IgnorePointer(
      child: Align(
        alignment: Alignment.topCenter,
        child: Transform.translate(
          offset: Offset(0, -24 + 60 * p),
          child: Opacity(
            opacity: refreshing ? 1 : p,
            child: Material(
              elevation: 3,
              shape: const CircleBorder(),
              color: Colors.white,
              child: Padding(
                padding: const EdgeInsets.all(8),
                child: SizedBox(
                  width: 22,
                  height: 22,
                  child: CircularProgressIndicator(
                    strokeWidth: 2.5,
                    value: refreshing ? null : p,
                    color: const Color(0xFF061DA1),
                  ),
                ),
              ),
            ),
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
