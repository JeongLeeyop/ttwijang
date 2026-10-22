import Firebase
import Flutter
import UIKit

@main
@objc class AppDelegate: FlutterAppDelegate, FlutterImplicitEngineDelegate {
  private var launchOptions: [UIApplication.LaunchOptionsKey: Any]?

  override func application(
    _ application: UIApplication,
    didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?
  ) -> Bool {
    FirebaseApp.configure()
    self.launchOptions = launchOptions
    // APNs 등록은 아래 firebase_messaging 초기화에서도 하지만, 엔진 생성 전에 미리 요청해 토큰을 빨리 받음
    application.registerForRemoteNotifications()
    return super.application(application, didFinishLaunchingWithOptions: launchOptions)
  }

  func didInitializeImplicitFlutterEngine(_ engineBridge: FlutterImplicitEngineBridge) {
    GeneratedPluginRegistrant.register(with: engineBridge.pluginRegistry)

    // UIScene + 암시적 엔진 구조에선 플러그인이 앱 실행 완료(didFinishLaunching) 뒤에 등록되어,
    // firebase_messaging이 UIApplicationDidFinishLaunchingNotification에서 하던 초기화가 통째로 빠짐:
    //   APNs 등록, 알림 센터 delegate 지정(포그라운드 알림 표시·onMessage), 알림 탭(onMessageOpenedApp),
    //   알림으로 앱을 연 경우(getInitialMessage).
    // → 등록 직후 그 초기화 메서드를 실행 옵션과 함께 직접 호출해 준다.
    let selector = NSSelectorFromString("application_onDidFinishLaunchingNotification:")
    if let messaging = engineBridge.pluginRegistry.valuePublished(byPlugin: "FLTFirebaseMessagingPlugin") as? NSObject,
       messaging.responds(to: selector) {
      let notification = Notification(
        name: UIApplication.didFinishLaunchingNotification,
        object: UIApplication.shared,
        userInfo: launchOptions.map { Dictionary(uniqueKeysWithValues: $0.map { ($0.key as AnyHashable, $0.value) }) })
      messaging.perform(selector, with: notification)
    }
  }
}
