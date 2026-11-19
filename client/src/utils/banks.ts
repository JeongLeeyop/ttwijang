// 이니시스 지급대행(AML) 은행코드 — 백엔드 SettlementPayoutService.BANKS, 관리자 settlement/index.vue와 같은 목록
export const BANKS: { code: string, name: string }[] = [
  ['002', '산업은행'], ['003', '기업은행'], ['004', '국민은행'], ['007', '수협은행'], ['011', 'NH농협은행'],
  ['020', '우리은행'], ['023', 'SC제일은행'], ['027', '한국씨티은행'], ['031', 'iM뱅크'], ['032', '부산은행'],
  ['034', '광주은행'], ['035', '제주은행'], ['037', '전북은행'], ['039', '경남은행'], ['045', '새마을금고'],
  ['048', '신협'], ['050', '저축은행'], ['064', '산림조합'], ['071', '우체국'], ['081', '하나은행'],
  ['088', '신한은행'], ['089', '케이뱅크'], ['090', '카카오뱅크'], ['092', '토스뱅크'],
  ['209', '유안타증권'], ['218', 'KB증권'], ['227', '다올투자증권'], ['238', '미래에셋증권'], ['240', '삼성증권'],
  ['243', '한국투자증권'], ['247', 'NH투자증권'], ['261', '교보증권'], ['262', 'iM증권'], ['263', '현대차증권'],
  ['264', '키움증권'], ['265', 'LS증권'], ['266', 'SK증권'], ['267', '대신증권'], ['269', '한화투자증권'],
  ['270', '하나증권'], ['271', '토스증권'], ['278', '신한투자증권'], ['279', 'DB금융투자'], ['280', '유진투자증권'],
  ['287', '메리츠증권'],
].map(([code, name]) => ({ code, name }));

export function bankName(code?: string | null): string {
  return BANKS.find((b) => b.code === code)?.name || code || '';
}

// 자유 입력된 은행명(예: "국민", "카카오뱅크")으로 은행코드 추정
export function guessBankCode(name?: string | null): string {
  if (!name) return '';
  const normalized = name.replace(/\s|은행|뱅크/g, '');
  if (!normalized) return '';
  const found = BANKS.find((b) => {
    const n = b.name.replace(/\s|은행|뱅크/g, '');
    return n && (normalized.includes(n) || n.includes(normalized));
  });
  return found ? found.code : '';
}
