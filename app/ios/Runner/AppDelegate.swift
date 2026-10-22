import Firebase
import Flutter
import UIKit

@main
@objc class AppDelegate: FlutterAppDelegate, FlutterImplicitEngineDelegate {
  override func application(
    _ application: UIApplication,
    didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?
  ) -> Bool {
    FirebaseApp.configure()
    // firebase_messaging 플러그인이 등록 시 호출하는 registerForRemoteNotifications가 UIScene + 암시적 엔진
    // 구조에선 효과가 없어 APNs 토큰이 오지 않았음 → FCM 토큰 미발급 → user_fcm_token 미등록(iOS 푸시 불가).
    // 앱 시작 시 직접 등록해야 APNs 토큰이 발급됨(권한 팝업과 무관하게 호출 가능).
    application.registerForRemoteNotifications()
    return super.application(application, didFinishLaunchingWithOptions: launchOptions)
  }

  func didInitializeImplicitFlutterEngine(_ engineBridge: FlutterImplicitEngineBridge) {
    GeneratedPluginRegistrant.register(with: engineBridge.pluginRegistry)
  }
}
