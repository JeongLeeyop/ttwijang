import 'dart:io';

import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';

/// 백그라운드/종료 상태에서 메시지가 도착했을 때 호출됨.
/// FCM notification payload가 있으면 OS가 알아서 표시해주므로 여기서는 별도 처리 없음.
/// top-level 함수여야 함(Flutter 백그라운드 isolate 진입점 요구사항).
@pragma('vm:entry-point')
Future<void> firebaseMessagingBackgroundHandler(RemoteMessage message) async {}

/// FCM 토큰 발급/갱신, 포그라운드 알림 표시, 알림 탭 시 이동(actionUrl) 처리를 담당.
/// 웹(Vue) 쪽으로의 토큰 전달과 로그인 연동은 [WebViewScreen]에서 이 서비스를 사용해 처리함.
class PushNotificationService {
  PushNotificationService._();

  static final PushNotificationService instance = PushNotificationService._();

  final FirebaseMessaging _messaging = FirebaseMessaging.instance;
  final FlutterLocalNotificationsPlugin _localNotifications =
      FlutterLocalNotificationsPlugin();

  static const _channelId = 'ttwijang_default';

  /// 알림을 탭했을 때(포그라운드 로컬 알림 또는 백그라운드에서 열린 경우 공통) 호출됨.
  /// 백엔드가 보낸 data payload의 actionUrl을 그대로 전달함.
  void Function(String actionUrl)? onNotificationTap;

  bool _initialized = false;

  Future<void> initialize() async {
    if (_initialized) return;
    _initialized = true;

    FirebaseMessaging.onBackgroundMessage(firebaseMessagingBackgroundHandler);

    await _messaging.requestPermission(alert: true, badge: true, sound: true);

    // iOS는 앱이 켜져 있을 때 OS가 FCM 알림 배너를 직접 띄우게 함(로컬 알림으로 다시 띄우면 중복).
    await _messaging.setForegroundNotificationPresentationOptions(
        alert: true, badge: true, sound: true);

    const androidInit = AndroidInitializationSettings('@mipmap/ic_launcher');
    const iosInit = DarwinInitializationSettings();
    await _localNotifications.initialize(
      const InitializationSettings(android: androidInit, iOS: iosInit),
      onDidReceiveNotificationResponse: (details) {
        final payload = details.payload;
        if (payload != null && payload.isNotEmpty) {
          onNotificationTap?.call(payload);
        }
      },
    );
    await _localNotifications
        .resolvePlatformSpecificImplementation<
            AndroidFlutterLocalNotificationsPlugin>()
        ?.createNotificationChannel(const AndroidNotificationChannel(
          _channelId,
          '뛰장 알림',
          importance: Importance.high,
        ));

    // 안드로이드는 앱이 포그라운드일 때 FCM이 배너를 자동으로 띄워주지 않으므로 직접 표시.
    FirebaseMessaging.onMessage.listen(_showForegroundNotification);

    // 백그라운드 상태에서 알림을 탭해 앱이 열린 경우.
    FirebaseMessaging.onMessageOpenedApp.listen(_handleOpenedMessage);

    // 종료 상태에서 알림을 탭해 앱이 시작된 경우.
    final initialMessage = await _messaging.getInitialMessage();
    if (initialMessage != null) {
      _handleOpenedMessage(initialMessage);
    }
  }

  /// iOS는 APNs 토큰이 없으면(Push Notifications capability 미설정, 시뮬레이터 등) 예외를 던지므로
  /// null로 처리 — 토큰을 못 받아도 웹뷰 로딩 흐름은 계속되어야 함.
  ///
  /// iOS는 APNs 등록이 비동기라 앱 시작 직후엔 APNs 토큰이 아직 없어서 getToken()이 바로 실패하고,
  /// 이후 onTokenRefresh도 오지 않아 FCM 토큰이 영영 전달되지 않았음 — APNs 토큰이 잡힐 때까지 기다림.
  Future<String?> getToken() async {
    try {
      if (Platform.isIOS) {
        var apnsToken = await _messaging.getAPNSToken();
        for (var i = 0; apnsToken == null && i < 20; i++) {
          await Future.delayed(const Duration(milliseconds: 500));
          apnsToken = await _messaging.getAPNSToken();
        }
        if (apnsToken == null) return null;
      }
      return await _messaging.getToken();
    } catch (_) {
      return null;
    }
  }

  void listenTokenRefresh(void Function(String token) onToken) {
    _messaging.onTokenRefresh.listen(onToken);
  }

  Future<void> _showForegroundNotification(RemoteMessage message) async {
    // iOS는 setForegroundNotificationPresentationOptions로 OS가 표시함
    if (Platform.isIOS) return;
    final notification = message.notification;
    if (notification == null) return;

    const androidDetails = AndroidNotificationDetails(
      _channelId,
      '뛰장 알림',
      importance: Importance.high,
      priority: Priority.high,
    );
    const details = NotificationDetails(
      android: androidDetails,
      iOS: DarwinNotificationDetails(),
    );

    await _localNotifications.show(
      notification.hashCode,
      notification.title,
      notification.body,
      details,
      payload: message.data['actionUrl'] as String?,
    );
  }

  void _handleOpenedMessage(RemoteMessage message) {
    final actionUrl = message.data['actionUrl'] as String?;
    if (actionUrl != null && actionUrl.isNotEmpty) {
      onNotificationTap?.call(actionUrl);
    }
  }
}
