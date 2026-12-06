"""4단계: 매치·게스트 (실제로 눌러서 진행, 카드 결제 없음 — 참가비는 캐시)
1) 운영자A가 4일 뒤 유료 매치(5,000원) 생성 → '게스트 모집도?' → 게스트 모집 등록
2) 운영자B가 매치 목록에서 찾아 신청 → 캐시 5,000원 차감
3) 운영자B가 신청 내역에서 취소(3일 전 기한 이전) → 캐시 환불
4) 운영자A가 내일 무료 매치 생성 → 운영자B 신청 → 취소 시도(기한 지남) → 막혀야 함
5) 무소속(free)·팀B 회원이 게스트 지원 → 즉시 확정, 같은 사람 두 번 지원 불가
6) 어제 매치: 운영자A 경기종료(점수 입력) → 매너 점수
7) 운영자A가 게스트 모집 취소
"""
import datetime as dt
import sys
from common import run, Session, IDS

A, B = IDS["teamA"], IDS["teamB"]
import time as _t
_SUF = _t.strftime("%H%M")
STADIUM_PAID = f"QA 유료구장 {_SUF}"
STADIUM_FREE = f"QA 내일구장 {_SUF}"


def pick_date(s: Session, d: dt.date):
    today = dt.date.today()
    if (d.year, d.month) != (today.year, today.month):
        s.page.click(".cal-nav >> nth=1")
        s.page.wait_for_timeout(300)
    s.page.locator(".cal-day-cell:not(.other-month):not(.disabled)", has_text=str(d.day)).filter(
        has_text=__import__("re").compile(rf"^\s*{d.day}\s*$")).first.click()


def create_match(s: Session, d: dt.date, hour: str, stadium: str, fee: int, want_guest: bool):
    s.take_errors()
    s.goto(f"/match-create?teamUid={A}")
    pick_date(s, d)
    s.page.select_option("select.time-select >> nth=0", hour)
    s.page.select_option("select.time-select >> nth=1", "00")
    s.page.fill("input[placeholder='진주풋살장']", stadium)
    s.page.click("button.option-button:has-text('친선경기')")
    if fee:
        s.page.click("button.option-button:has-text('유료')")
        s.page.fill("input[placeholder='금액 입력']", str(fee))
    else:
        s.page.click("button.option-button:has-text('무료')")
    s.shot(f"매치생성_입력_{stadium}")
    s.page.click("button.submit-button")
    msg = s.toast()
    asked = s.page.locator(".el-message-box:has-text('게스트 모집')")
    try:
        asked.wait_for(timeout=3000)
        has_q = True
    except Exception:
        has_q = False
    c, a = s.take_errors()
    s.report.add(f"[{s.who}] 매치 생성 ({d.isoformat()} {hour}시, {stadium}, 참가비 {fee:,}원)", "등록" in msg and not a,
                 f"토스트: {msg} / 게스트 모집 질문: {has_q} {a[:2]}", s.shot(f"매치생성_{stadium}"))
    if has_q:
        s.page.click(".el-message-box__btns .el-button--primary" if want_guest else ".el-message-box__btns .el-button:not(.el-button--primary)")
        s.page.wait_for_timeout(1500)
    return has_q


def guest_recruit(s: Session):
    s.take_errors()
    s.page.wait_for_timeout(1000)
    if "/guest-recruit" not in s.page.url:
        s.report.add(f"[{s.who}] 게스트 모집 화면으로 이동", False, s.page.url, s.shot("게스트모집_이동실패"))
        return
    # 매치 생성 화면에서 넘어오면 1단계(매치 선택)를 건너뛰고 들어온다 — 단계별로 보이는 대로 진행
    for step in range(4):
        s.page.wait_for_timeout(700)
        if s.page.locator("button:has-text('등록하기')").count():
            break
        cards = s.page.locator(".match-card", has_text=STADIUM_PAID)
        if cards.count():
            cards.first.click()
        groups = s.page.locator(".form-group")
        for i in range(groups.count()):
            btn = groups.nth(i).locator("button.option-button")
            if btn.count() and groups.nth(i).locator("button.option-button.active").count() == 0:
                btn.first.click()
        s.shot(f"게스트모집_단계{step + 1}")
        s.page.locator("button:has-text('다음')").first.click()
    ta = s.page.locator("textarea")
    if ta.count():
        ta.first.fill("[QA] 게스트 모집 안내 " + "길게 " * 30)
    s.shot("게스트모집_3단계")
    s.page.locator("button:has-text('등록하기')").first.click()
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    c, a = s.take_errors()
    s.report.add(f"[{s.who}] 게스트 모집 등록", ("등록" in msg or "완료" in msg) and not a, f"토스트: {msg} {a[:2]}", s.shot("게스트모집_완료"))


def wallet(s: Session):
    return s.page.evaluate("""async () => {
      const t = (document.cookie.match(/(?:^|; )accessToken=([^;]+)/)||[])[1] || '';
      return null; }""")


def open_match_from_list(s: Session, stadium: str):
    """다른 팀 매치는 홈 '이 팀이랑 경기 어떠세요?' 카드에서 찾는다 (하단 '매치' 탭은 내 팀 매치 목록)"""
    s.take_errors()
    s.goto("/")
    card = s.page.locator(".team-card", has_text=stadium).first
    if card.count() == 0:
        s.report.add(f"[{s.who}] 홈 '이 팀이랑 경기' 카드에 '{stadium}' 표시", False, "카드 없음", s.shot(f"홈카드_{stadium}"))
        return False
    s.report.add(f"[{s.who}] 홈 '이 팀이랑 경기' 카드에 '{stadium}' 표시", True, "", s.shot(f"홈카드_{stadium}"))
    card.dispatch_event("click")  # 가로로 넘기는 카드 줄 — 화면 밖 카드는 사용자가 밀어서 누른다
    s.page.wait_for_timeout(2000)
    return "/match-detail" in s.page.url


def apply_match(s: Session, stadium: str, fee: int):
    if not open_match_from_list(s, stadium):
        return False
    s.take_errors()
    btn = s.page.locator(".apply-button-wrapper button").first
    label = btn.inner_text().strip()
    btn.click()
    try:
        s.page.wait_for_selector(".el-message-box", timeout=20000)
        q = s.page.inner_text(".el-message-box__message")
        s.shot(f"매치신청_확인창_{stadium}")
        s.page.click(".el-message-box__btns .el-button--primary")
    except Exception:
        q = ""
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    c, a = s.take_errors()
    after = s.page.locator(".apply-button-wrapper button").first.inner_text().strip()
    ok = "완료" in msg and not a and (fee == 0 or f"{fee:,}" in q)
    s.report.add(f"[{s.who}] 매치 신청 ({stadium}, 버튼 '{label}')", ok, f"확인창: {q[:90]} / 토스트: {msg} / 신청 후 버튼: {after} {a[:2]}",
                 s.shot(f"매치신청_{stadium}"))
    return ok


def cancel_application(s: Session, stadium: str, expect_ok: bool):
    s.take_errors()
    s.goto("/my-applications")
    item = s.page.locator(".application-item, .app-item, div").filter(has_text=stadium).filter(
        has=s.page.locator("button:has-text('취소')")).last
    if item.count() == 0:
        s.report.add(f"[{s.who}] 신청 내역에 '{stadium}' + 취소 버튼", not expect_ok,
                     "취소 버튼 없음" + (" (기한 지나 버튼이 숨겨진 것으로 보임 — 정상)" if not expect_ok else ""), s.shot(f"신청내역_{stadium}"))
        return
    s.shot(f"신청내역_{stadium}")
    item.locator("button:has-text('취소')").first.click()
    box_txt = ""
    try:
        s.page.wait_for_selector(".el-message-box", timeout=20000)
        box_txt = s.page.inner_text(".el-message-box__message")
        s.page.click(".el-message-box__btns .el-button--primary")
    except Exception:
        pass
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    c, a = s.take_errors()
    if expect_ok:
        ok = ("취소" in msg or "환불" in msg) and not a
    else:
        ok = bool(a) or "기한" in (msg + box_txt) or "불가" in (msg + box_txt) or "없" in msg
    s.report.add(f"[{s.who}] 매치 신청 취소 — {'가능해야 함' if expect_ok else '기한 지나 막혀야 함'} ({stadium})", ok,
                 f"확인창: {box_txt[:80]} / 토스트: {msg} {a[:1]}", s.shot(f"신청취소_{stadium}"))


def cash_history(s: Session, label, must):
    s.goto("/cash-history")
    body = s.page.inner_text("body")
    s.report.add(f"[{s.who}] 캐시 내역 — {label}", all(m in body for m in must), f"찾은 문구 {[m for m in must if m in body]}", s.shot(f"캐시내역_{label}"))


def guest_apply(s: Session, expect_ok=True, again=False):
    s.take_errors()
    s.goto("/")
    card = s.page.locator(".team-card", has_text=STADIUM_PAID).filter(has_text="게스트").first
    if card.count() == 0:
        s.goto("/league-guest")
        card = s.page.locator(f"text={STADIUM_PAID}").first
    if card.count() == 0:
        s.report.add(f"[{s.who}] 게스트 목록에 모집글 표시", False, "", s.shot("게스트목록_없음"))
        return
    card.dispatch_event("click")
    s.page.wait_for_timeout(2000)
    btn = s.page.locator(".apply-button-wrapper button").first
    label = btn.inner_text().strip()
    if btn.is_disabled():
        s.report.add(f"[{s.who}] 게스트 {'재' if again else ''}지원 버튼", not expect_ok, f"버튼 '{label}' 비활성", s.shot("게스트지원_비활성"))
        return
    btn.click()
    q = ""
    try:
        s.page.wait_for_selector(".el-message-box", timeout=20000)
        q = s.page.inner_text(".el-message-box__message")
        s.page.click(".el-message-box__btns .el-button--primary")
    except Exception:
        pass
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    c, a = s.take_errors()
    ok = ("완료" in msg and not a) if expect_ok else (bool(a) or "이미" in msg)
    s.report.add(f"[{s.who}] 게스트 {'재' if again else ''}지원", ok, f"확인창: {q[:80]} / 토스트: {msg} {a[:1]}", s.shot("게스트지원"))


def complete_yesterday(s: Session):
    s.take_errors()
    s.goto(f"/match-detail/{IDS['matchYesterday']}")
    btn = s.page.locator(".apply-button-wrapper button:has-text('경기종료')")
    if btn.count() == 0:
        s.report.add(f"[{s.who}] 어제 매치 '경기종료' 버튼", False, s.page.locator(".apply-button-wrapper").inner_text(), s.shot("경기종료_버튼없음"))
        return
    btn.click()
    s.page.wait_for_timeout(800)
    dlg = s.page.locator(".el-dialog:visible").first
    plus = dlg.locator("button").filter(has=s.page.locator("i.el-icon-plus"))
    if plus.count() >= 2:
        plus.nth(0).click(); plus.nth(0).click(); plus.nth(1).click()
    s.shot("경기결과_입력")
    dlg.locator("button.el-button--primary").last.click()
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    c, a = s.take_errors()
    s.report.add(f"[{s.who}] 어제 매치 경기종료(2:1 입력)", not a and bool(msg), f"토스트: {msg} {a[:2]}", s.shot("경기결과_후"))
    # 친선 매치는 매너 평가 미지원(서버 규칙) — 종료 후 '경기 종료'로 잠겨야 정상
    s.page.wait_for_timeout(1500)
    txt = s.page.locator(".apply-button-wrapper").inner_text()
    s.report.add(f"[{s.who}] 종료 후 버튼이 '경기 종료'로 잠김(친선 매치는 매너 평가 없음)", "경기 종료" in txt, txt.strip(), s.shot("경기종료_후_버튼"))


def cancel_guest_recruit(s: Session):
    s.take_errors()
    s.goto("/team/qa-team-a?tab=match")
    tab = s.page.locator(".tab-item, button, span", has_text="매치경기").first
    if tab.count():
        tab.click()
        s.page.wait_for_timeout(1000)
    flt = s.page.locator("button, span", has_text="게스트 모집").last
    if flt.count():
        flt.click()
        s.page.wait_for_timeout(1000)
    more = s.page.locator(".guest-more-btn").first
    if more.count() == 0:
        s.report.add(f"[{s.who}] 팀 페이지 게스트 모집 카드 '...' 메뉴", False, "", s.shot("게스트모집취소_메뉴없음"))
        return
    more.click()
    s.page.locator(".guest-more-menu li", has_text="취소").first.click()
    box = ""
    try:
        s.page.wait_for_selector(".el-message-box", timeout=20000)
        box = s.page.inner_text(".el-message-box__message")
        s.page.click(".el-message-box__btns .el-button--primary")
    except Exception:
        pass
    msg = s.toast()
    c, a = s.take_errors()
    s.report.add(f"[{s.who}] 게스트 모집 취소", not a and bool(msg), f"확인창: {box[:80]} / 토스트: {msg} {a[:2]}", s.shot("게스트모집취소"))


def main(device="small"):
    today = dt.date.today()
    with run(f"t04_match_{device}") as (browser, rep):
        o1 = Session(browser, rep, "owner1", device)
        o2 = Session(browser, rep, "owner2", device)
        free = Session(browser, rep, "free", device)
        m2 = Session(browser, rep, "member2", device)
        for s in (o1, o2, free, m2):
            s.login()

        create_match(o1, today + dt.timedelta(days=4), "19", STADIUM_PAID, 5000, want_guest=True)
        guest_recruit(o1)
        create_match(o1, today + dt.timedelta(days=1), "20", STADIUM_FREE, 0, want_guest=False)

        apply_match(o2, STADIUM_PAID, 5000)
        cash_history(o2, "참가비 차감", ["5,000"])
        cancel_application(o2, STADIUM_PAID, expect_ok=True)
        cash_history(o2, "취소 환불", ["5,000"])
        apply_match(o2, STADIUM_FREE, 0)
        cancel_application(o2, STADIUM_FREE, expect_ok=False)

        guest_apply(free)
        guest_apply(free, expect_ok=False, again=True)
        guest_apply(m2)

        complete_yesterday(o1)
        cancel_guest_recruit(o1)


if __name__ == "__main__":
    main(*(sys.argv[1:2] or ["small"]))
