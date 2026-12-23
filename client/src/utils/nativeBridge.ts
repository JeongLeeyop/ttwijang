import { getToken } from '@/utils/cookies';
import { saveFcmToken, deleteFcmToken } from '@/api/user';

/**
 * 안드로이드/iOS 앱(Flutter WebView 셸)에서 FCM 토큰을 받는 브리지.
 * 네이티브 쪽이 토큰을 얻으면 아래 이벤트로 전달함:
 *   window.dispatchEvent(new CustomEvent('nativeFcmToken', { detail: token }))
 * 웹 브라우저로 접속했을 때는 이벤트가 발생하지 않으므로 아무 동작도 하지 않음.
 */
let pendingFcmToken: string | null = null;
let lastSentFcmToken: string | null = null;

function trySend(): void {
  if (!pendingFcmToken || !getToken()) return;
  const token = pendingFcmToken;
  saveFcmToken(token).then(() => {
    lastSentFcmToken = token;
  }).catch(() => {
    // 다음 로그인 시점에 resendFcmTokenIfPending()로 재시도됨
  });
}

export function initNativeBridge(): void {
  window.addEventListener('nativeFcmToken', (e: Event) => {
    pendingFcmToken = (e as CustomEvent<string>).detail;
    trySend();
  });
}

/** 로그인 완료 시점에 호출 — 로그인 전에 토큰이 먼저 도착했던 경우 이때 전송됨 */
export function resendFcmTokenIfPending(): void {
  trySend();
}

/** 로그아웃 시점에 호출 — 이 기기로는 더 이상 이 계정에 푸시가 가지 않도록 해제 */
export function clearFcmTokenOnLogout(): void {
  if (lastSentFcmToken) {
    // 로그인 토큰이 지워지기 전에 지금 값을 잡아 둔다(LogOut이 바로 다음 줄에서 지운다)
    const accessToken = window.localStorage.getItem('jwttoken');
    deleteFcmToken(lastSentFcmToken, accessToken).catch(() => {
      // 무시 — 로그아웃 흐름을 막지 않음
    });
  }
  lastSentFcmToken = null;
}
