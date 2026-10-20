/**
 * 첨부파일(이미지) URL — 값은 fileUid, '/api/attached-file/{uid}', 외부 URL 셋 중 하나로 저장돼 있음.
 * width를 주면 백엔드가 그 가로 크기(200/480/960 중 가까운 값)로 줄인 썸네일을 내려줌.
 * 원본은 평균 1MB·최대 수 MB라 목록·로고에 그대로 쓰면 모바일에서 느림 — 작게 보이는 곳은 꼭 width 지정.
 */
export const THUMB = {
  /** 로고·프로필 등 작은 원형/아이콘 */
  SMALL: 200,
  /** 목록·피드 카드 이미지 */
  MEDIUM: 480,
  /** 상세 화면 본문 이미지 */
  LARGE: 960,
};

const ATTACHED_FILE_PATH = '/api/attached-file/';

export function fileUrl(raw: string | null | undefined, width?: number): string {
  if (!raw) return '';
  // 외부 URL·data:/blob: 미리보기·번들 에셋(파일명에 '.' 포함)은 그대로 — uid엔 ':'·'.'이 없음
  if (!raw.startsWith('/') && /[:.]/.test(raw)) return raw;
  const url = raw.startsWith('/') ? raw : `${ATTACHED_FILE_PATH}${raw}`;
  if (!width || !url.startsWith(ATTACHED_FILE_PATH) || url.includes('?')) return url;
  return `${url}?w=${width}`;
}
