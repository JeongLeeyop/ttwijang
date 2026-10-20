package kr.ttwijang.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.net.URISyntaxException
import java.util.Locale

class MainActivity : FlutterActivity() {

    /**
     * 앱 언어를 한국어로 고정 — 웹뷰는 앱 언어로 Accept-Language를 보내서, 휴대폰이 영어면 카카오 로그인 등
     * 외부 페이지가 영어로 떴다(국내 전용 서비스). iOS는 Info.plist CFBundleLocalizations=ko로 같은 처리.
     */
    override fun attachBaseContext(newBase: Context) {
        applyKoreanDefault()
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(KOREAN)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    // 화면 회전 등 설정 변경 시 시스템 언어로 되돌아가지 않도록 다시 적용
    override fun onConfigurationChanged(newConfig: Configuration) {
        applyKoreanDefault()
        super.onConfigurationChanged(newConfig)
    }

    private fun applyKoreanDefault() {
        Locale.setDefault(KOREAN)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            LocaleList.setDefault(LocaleList(KOREAN))
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "kr.ttwijang.app/intent")
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "launchIntentUrl" -> result.success(launchIntentUrl(call.arguments as String))
                    else -> result.notImplemented()
                }
            }
    }

    /**
     * intent:// (intent:#Intent;...) URL 처리 — url_launcher는 이를 Intent.parseUri로 해석하지 못해
     * 아무 반응이 없었음(이니시스 앱 다운로드, 카카오톡 로그인 모두 해당).
     * - manual.inicis.com/pay/pro.html "(WebView) 앱 연동 참고사항": 앱이 없으면 패키지명으로 마켓 이동
     * - 카카오 JS SDK(Kakao.Auth.authorize): 카카오톡이 없으면 browser_fallback_url(카카오 웹 로그인)을
     *   같은 웹뷰에서 열어야 로그인 결과(redirect)가 앱으로 돌아옴 → 외부 브라우저로 열지 않고 Dart에 반환
     *
     * @return 웹뷰에서 대신 로드해야 할 URL(browser_fallback_url). 없으면 null.
     */
    private fun launchIntentUrl(url: String): String? {
        val intent = try {
            Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
        } catch (e: URISyntaxException) {
            return null
        }
        try {
            startActivity(intent.apply { addCategory(Intent.CATEGORY_BROWSABLE) })
            return null
        } catch (e: ActivityNotFoundException) {
            // 앱 미설치 → 아래에서 폴백/마켓 처리
        }
        val fallback = intent.getStringExtra("browser_fallback_url")
        if (!fallback.isNullOrEmpty()) return fallback

        val packageName = intent.`package`
        if (!packageName.isNullOrEmpty()) {
            startView("market://details?id=$packageName")
                || startView("https://play.google.com/store/apps/details?id=$packageName")
        }
        return null
    }

    private fun startView(url: String): Boolean = try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }

    companion object {
        private val KOREAN: Locale = Locale.KOREA
    }
}
