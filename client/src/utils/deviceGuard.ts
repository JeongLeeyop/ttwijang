/**
 * PC 접속 차단 (2026-12-24, 12/6 회의 요청 14번)
 *
 * 뛰장은 모바일 전용 — 폰 브라우저와 앱(웹뷰)만 들어올 수 있다. 판단 순서:
 * 1) 앱 웹뷰: window.flutter_inappwebview가 있으면 모바일(안드로이드·iOS 앱)
 * 2) 사용자 에이전트에 Android / iPhone / iPad / iPod / Mobile — 폰 브라우저, 카카오톡·네이버 등 인앱 브라우저 포함
 * 3) Client Hints(userAgentData.mobile)
 * 4) iPadOS 사파리: 'Macintosh'로 자신을 PC처럼 소개하지만 터치 포인트가 여러 개
 * 5) 안드로이드 크롬 '데스크톱 사이트' 모드: 리눅스 PC처럼 소개하지만 입력이 손가락뿐(pointer: coarse, 마우스 없음)
 *    — 터치스크린 노트북은 마우스·트랙패드(any-pointer: fine)가 있어 PC로 남는다
 *
 * 정책 페이지(약관·개인정보처리방침 등)와 계정 삭제 안내는 PC에서도 열린다 — 앱 마켓 심사·검색에서 PC로 여는 링크.
 * 관리자(/adm/)·소개 페이지(/intro/)는 별도 사이트라 영향 없음.
 */

const PC_ALLOWED_PATHS = [
  '/terms',
  '/privacy',
  '/refund-policy',
  '/business-info',
  '/service-info',
  '/account-delete',
];

export function isMobileDevice(): boolean {
  const w = window as any;
  const nav = navigator as any;
  if (w.flutter_inappwebview) return true;
  const ua: string = nav.userAgent || '';
  if (/Android|iPhone|iPad|iPod|Mobile/i.test(ua)) return true;
  if (nav.userAgentData && nav.userAgentData.mobile === true) return true;
  const touchPoints = nav.maxTouchPoints || 0;
  if (/Macintosh/.test(ua) && touchPoints > 1) return true;
  try {
    const coarse = window.matchMedia('(pointer: coarse)').matches;
    const hasFinePointer = window.matchMedia('(any-pointer: fine)').matches;
    if (touchPoints > 0 && coarse && !hasFinePointer) return true;
  } catch (e) {
    // matchMedia 미지원 — 아래에서 PC로 판단
  }
  return false;
}

/** 개발 중(npm run serve)에는 막지 않는다. 로컬에서 차단 화면을 보려면 localStorage 'ttwijang.pcBlockTest'='1' */
function isGuardEnabled(): boolean {
  if (process.env.NODE_ENV === 'production') return true;
  try {
    return window.localStorage.getItem('ttwijang.pcBlockTest') === '1';
  } catch (e) {
    return false;
  }
}

const blockedDevice = isGuardEnabled() && !isMobileDevice();

export function isPcBlocked(path: string): boolean {
  if (!blockedDevice) return false;
  return !PC_ALLOWED_PATHS.some((p) => path === p || path.startsWith(`${p}/`));
}
