# 실서버 화면 자동 점검 (Playwright)

순서: `qa/01_seed.sql` 실서버 투입 → 스크립트 실행 → `qa/02_cleanup.sql` 로 정리

```bash
python3 -m venv pw && pw/bin/pip install playwright && pw/bin/playwright install chromium
cd qa/e2e
../../pw/bin/python t01_pages.py small     # 전체 화면 열람 (작은 안드로이드 360px)
../../pw/bin/python t01_pages.py iphone    # 아이폰 크기
../../pw/bin/python t02_team_flow.py       # 가입 신청→승인→가입비 캐시 결제, 글·댓글
../../pw/bin/python t03_admin.py           # 관리자 메뉴 전체 (조회만)
```

- 결과: `out/<이름>/report.md` + 단계별 캡처
- 실제 카드 결제, 정산 지급, SMS/소셜 로그인은 자동화하지 않는다 (실기기에서 직접)
- 앱은 `<meta viewport width=480>` 고정이라 어떤 폰이든 480px로 그려 축소된다
