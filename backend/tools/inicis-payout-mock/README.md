# 정산·지급대행 로컬 테스트 도구

실제 돈을 움직이지 않고 **정산서 생성 → 이니시스 지급 요청 → 송금결과 반영 → 사용내역·알림**까지 확인하는 도구.
**로컬 개발 DB(ttwijang0812)에서만 쓸 것 — 운영 DB 금지.**

| 파일 | 역할 |
|------|------|
| `mock_inicis.py` | 이니시스 지급대행 API 모의 서버 (127.0.0.1:9099). 응답은 `state.json`으로 바꾼다 |
| `seed.sql` | 테스트 매치·결제 데이터 (uid가 전부 `vt-`로 시작). 지난달 정산 기대값 총액 **25,000원** → 지급액 **23,700원** (수수료 3.2% 800원 + 송금 500원) |
| `cleanup.sql` | seed 데이터와 테스트 중 만든 정산서·원장·알림·사용내역(SETTLEMENT) 삭제 |

## 1. 실행

```bash
# ① 모의 서버
python3 backend/tools/inicis-payout-mock/mock_inicis.py

# ② 백엔드 — 반드시 development 프로필 (application.yml 기본값이 product일 수 있음)
cd backend
mvn -q -o spring-boot:run -Dspring-boot.run.profiles=development \
  -Dspring-boot.run.arguments="--inicis.payout.api-key=MOCKKEY123 --inicis.payout.base-url=http://127.0.0.1:9099/rest/api/openmall"

# ③ 테스트 데이터
mysql -h127.0.0.1 -uttwijang -p ttwijang0812 < backend/tools/inicis-payout-mock/seed.sql
#    → 대상 팀 uid / 팀 이름 / 정산 월(지난달) / 기대 금액 25000 이 출력된다

# ④ 관리자 화면 (admin/) 실행 후 ROLE_ADMIN 계정으로 로그인 → 정산 관리
```

끝나면:

```bash
mysql -h127.0.0.1 -uttwijang -p ttwijang0812 < backend/tools/inicis-payout-mock/cleanup.sql
```

## 2. seed 데이터가 확인하는 것

| 데이터 | 기대 |
|--------|------|
| 지지난달 결제 + 지난달 경기 (vt-c1, c2) | **지난달** 정산에 잡힘 (경기일 기준 귀속) |
| c2 신청 취소 환불 (vt-c3) | -10,000 상계 |
| 지난달 경기 결제 (vt-c4), 가입비 (vt-c5) | 포함 |
| 미완료 경기 (vt-c6), 리그·게스트 결제 (vt-c7, c8) | **절대 포함되면 안 됨** |

→ 지난달 해당 팀 총액 = 10,000 + 10,000 − 10,000 + 10,000 + 5,000 = **25,000원**, 결제 4건.
→ 지급액 = 25,000 − 800(3.2%, 원 미만 버림) − 500(송금 수수료) = **23,700원** (정산 설정 기본값 기준, 2026-11-17~)

## 3. 시나리오 체크리스트 (관리자 화면)

| # | 할 일 | 기대 결과 |
|---|-------|-----------|
| 1 | 월별 정산 탭에서 지난달 조회 | 총액 25,000 · 수수료 −1,300 · 지급액 23,700, 상태 "정산서 없음" |
| 2 | 이번 달로 정산서 생성 시도 | 거부 (진행 중인 달) |
| 3 | 지난달 정산서 생성 | PENDING, 지급액 23,700 (DB `total_amount`=23700, `gross_amount`=25000) |
| 4 | 같은 팀·같은 달 다시 생성 | 거부 (중복) |
| 5 | 정산서 취소 → 다시 생성 | 원장이 풀렸다가 다시 담김, 금액 동일 |
| 6 | 지급 계좌 등록 (사업자번호·계좌·생년월일 등) | 서브몰 REGISTERED (`requests.log`에 upsert 전문) |
| 7 | 지급 요청 (지급일 = 다음 평일) | REQUESTED |
| 8 | 지급 요청 중 정산서 취소 / 계좌 변경 시도 | 거부 |
| 9 | 지급 취소 (지급일 전) | PENDING으로 복귀 (DEL → SB03) |
| 10 | 다시 지급 요청 → **지급일 지난 것처럼** 만들기 (아래 SQL) → 송금결과 확인 | 결과 없음이면 "대기" 그대로 |
| 11 | `state.json`에 성공 행 넣고 송금결과 확인 | COMPLETED + 운영자 알림 + 사용내역 1건 |
| 12 | 송금결과 확인 또 누르기 | 변화 없음 (중복 기록·중복 알림 없음) |
| 13 | (별도) 정산서를 수동 완료 | COMPLETED(MANUAL) + 사용내역 1건 "계좌이체" |

지급일이 지난 것처럼 만들기 (모의 서버 결과와 날짜를 맞춰야 매칭된다):

```sql
UPDATE settlement SET payout_date = DATE_FORMAT(CURDATE(), '%Y%m%d') WHERE uid = '<정산서 uid>';
SELECT payout_mall_id, payout_date, total_amount FROM settlement WHERE uid = '<정산서 uid>';
```

사용내역 확인:

```sql
SELECT amount, balance_after, description, reference_uid FROM cash_transaction
 WHERE type = 'SETTLEMENT' ORDER BY created_date DESC;
-- 정산서당 1건, balance_after = 지갑 잔액 그대로 (잔액은 안 변해야 함)
```

## 4. 모의 서버 응답 바꾸기 — `state.json`

파일만 고치면 재시작 없이 다음 요청부터 반영. 받은 요청은 `requests.log`에 남는다(헤더·Base64 본문 확인용).

```jsonc
{}                                                     // 모두 성공
{"payreq": {"code": "EM13", "msg": "익일 지급 오류"}}   // 지급 요청 거절 → FAILED
{"payreq": "drop"}                                     // 응답 없이 끊김 → REQUESTING(응답 불명). 자동 재시도 안 해야 정상
{"payreq_del": {"code": "EM08", "msg": "삭제 실패"}}    // 지급 취소/미접수 처리 실패
{"rows": [{"idMall": "TW00000001", "dtPay": "20261030", "amtSupply": "23700",
           "clPay": "01", "remitDtPay": "20261030", "svcType": "REQ"}]}  // 송금 성공 (clPay 01 외 값 = 실패)
```

`idMall`·`dtPay`·`amtSupply`는 정산서의 `payout_mall_id`·`payout_date`·`total_amount`(**수수료 뺀 지급액**)와 같아야 매칭된다.

응답 불명(REQUESTING) 건 정리: 관리자 화면 "미접수 처리". 지급일이 지났으면 "미접수 확인"을 직접 입력해야 한다(강제).
**실제 운영에서는 이니시스 관리자 화면에서 접수 여부를 먼저 확인한 뒤에만** 할 것.

## 5. 실제 이니시스로 확인하는 방법

1. **이니시스 테스트(스테이징) 환경** — 계약 담당자에게 지급대행 테스트 API 키/주소를 요청. 운영 키와 주소만 다르므로
   위 실행 명령의 `api-key`·`base-url`만 바꾸면 된다. (공인 IP 등록 필요할 수 있음)
2. **운영 소액 실검증** — 운영 키 설정 후, 본인(또는 회사) 계좌를 지급 계좌로 등록한 테스트 팀에
   1,000원 정도 정산서를 만들어 실제 지급 → 다음 날 송금결과 반영·통장 입금·지급대행 잔액 차감까지 확인.
   자동 정산/자동 지급은 이 확인이 끝날 때까지 **꺼 둘 것**.
