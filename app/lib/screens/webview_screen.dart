import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_inappwebview/flutter_inappwebview.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:url_launcher/url_launcher.dart';

import '../config/app_config.dart';
import '../services/push_notification_service.dart';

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
  );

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
                  pullToRefreshController: _pullToRefreshController,
                  onWebViewCreated: (controller) => _controller = controller,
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
                  shouldOverrideUrlLoading: (controller, action) async {
                    final uri = action.request.url;
                    if (uri == null) return NavigationActionPolicy.CANCEL;

                    if (uri.scheme == 'http' || uri.scheme == 'https') {
                      return NavigationActionPolicy.ALLOW;
                    }

                    // Non-http(s) schemes: bank/card apps, KakaoTalk, tel:,
                    // and any future PG (e.g. KG이니시스) intent/app-scheme
                    // URLs. Hand these off to the OS instead of letting the
                    // WebView fail to load them.
                    if (await canLaunchUrl(uri)) {
                      await launchUrl(
                        uri,
                        mode: LaunchMode.externalApplication,
                      );
                    }
                    return NavigationActionPolicy.CANCEL;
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
