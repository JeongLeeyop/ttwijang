"""7단계: 관리자 등록·수정 기능 (PC)
- 실제 사용자에게 보이거나 알림이 가는 것은 하지 않는다:
  · 공지 '등록'은 전체 회원에게 푸시가 가므로 입력 창까지만 확인하고 취소
  · 배너는 '비활성'으로 만들고 바로 삭제
  · 정산 지급 버튼은 누르지 않음
- 포인트 지급/차감, 회원 비활성→로그인 차단→다시 활성
- FAQ 등록→삭제, 리그 생성([QA], 테스트 지역)→삭제
- 신고 처리(기각), 팀 삭제 요청 승인 (6단계에서 만든 QA 데이터만)
"""
import datetime as dt
import sys
from common import run, Session, ADMIN_BASE, ACCOUNTS, PW, BASE

SUF = dt.datetime.now().strftime("%H%M")


def login(s: Session, who="admin"):
    s.goto(ADMIN_BASE + "/#/login", wait=0.8)
    s.page.fill("#username", ACCOUNTS[who])
    s.page.fill("#password", PW)
    s.page.click("button.login-submit")
    try:
        s.page.wait_for_url(lambda u: "login" not in u, timeout=40000)
    except Exception:
        pass
    return "login" not in s.page.url


def dlg(s: Session):
    return s.page.locator(".el-dialog__wrapper:visible .el-dialog").last


def item(s: Session, label):
    return dlg(s).locator(".el-form-item").filter(has=s.page.locator(f"label:text-is('{label}')")).first


def pick(s: Session, sel, text):
    sel.click()
    s.page.wait_for_timeout(500)
    s.page.locator(".el-select-dropdown:visible .el-select-dropdown__item", has_text=text).first.click()
    s.page.wait_for_timeout(500)


def date_in(s: Session, inp, value):
    inp.click()
    inp.fill(value)
    inp.press("Enter")
    s.page.wait_for_timeout(300)


def confirm(s: Session):
    try:
        s.page.wait_for_selector(".el-message-box", timeout=15000)
        t = s.page.inner_text(".el-message-box__message")
        s.page.click(".el-message-box__btns .el-button--primary")
        return t
    except Exception:
        return ""


def done(s: Session, label, words, shot, extra=""):
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    c, a = s.take_errors()
    ok = any(w in msg for w in words) and not a
    s.report.add(f"[admin] {label}", ok, f"{extra} 토스트: {msg} {a[:2]}".strip(), s.shot(shot))
    return ok


def search_user(s: Session, kw):
    s.goto(ADMIN_BASE + "/#/user")
    pick(s, s.page.locator(".el-select").first, "이메일")
    inp = s.page.locator("input[placeholder='검색어']").first
    inp.fill(kw)
    inp.press("Enter")
    row = s.page.locator(".el-table__body tr", has_text=kw.split("@")[0]).first
    try:
        row.wait_for(timeout=30000)
    except Exception:
        pass
    return row


def points(s: Session):
    for typ, amt in (("지급", 1000), ("차감", 500)):
        s.take_errors()
        row = search_user(s, "qa.free")
        row.locator("button:has-text('지급/차감')").click()
        s.page.wait_for_timeout(600)
        item(s, "유형").locator(f"label:has-text('{typ}')").click()
        num = item(s, "금액 (원)").locator("input")
        num.fill(str(amt))
        item(s, "사유").locator("input, textarea").first.fill(f"[QA] 자동 점검 {typ}")
        s.shot(f"포인트_{typ}_입력")
        dlg(s).locator(".el-dialog__footer button").last.click()
        confirm(s)
        done(s, f"포인트 {typ} {amt:,}원 (qa.free)", ["지급", "차감", "완료", "처리"], f"포인트_{typ}")
    s.goto(ADMIN_BASE + "/#/user")
    row = search_user(s, "qa.free")
    row.locator("button:has-text('내역')").first.click() if row.locator("button:has-text('내역')").count() else None
    s.page.wait_for_timeout(2000)
    body = s.page.inner_text("body")
    s.report.add("[admin] 포인트 내역에 지급·차감 표시", "[QA] 자동 점검 지급" in body and "[QA] 자동 점검 차감" in body, "", s.shot("포인트내역"))


def toggle_user(s: Session, browser, rep):
    s.take_errors()
    row = search_user(s, "qa.member2")
    btn = row.locator("button:has-text('비활성')")
    if btn.count() == 0:
        s.report.add("[admin] 회원 비활성 버튼", False, "", s.shot("비활성버튼없음"))
        return
    btn.click()
    confirm(s)
    done(s, "회원 비활성 (qa.member2)", ["비활성", "변경", "처리", "완료"], "회원비활성")
    u = Session(browser, rep, "member2", "small")
    ok = u.login()
    rep.rows.pop()  # login()이 남긴 행은 아래 판정으로 대체
    rep.add("[member2] 비활성 회원은 로그인 불가", not ok, u.page.url + " " + u.toast(2000), u.shot("비활성_로그인"))
    u.close()
    row = search_user(s, "qa.member2")
    row.locator("button", has_text="활성").filter(has_not_text="비활성").first.click()
    confirm(s)
    done(s, "회원 다시 활성", ["활성", "변경", "처리", "완료"], "회원활성")


def faq(s: Session, browser, rep):
    s.take_errors()
    s.goto(ADMIN_BASE + "/#/faq")
    s.page.locator("button:has-text('FAQ 등록')").click()
    s.page.wait_for_timeout(600)
    q = f"[QA] 자동 점검 질문 {SUF}"
    item(s, "카테고리").locator("input").fill("QA")
    item(s, "질문").locator("input, textarea").first.fill(q)
    item(s, "답변").locator("textarea, input").first.fill("자동 점검 답변입니다.\n둘째 줄")
    s.shot("FAQ_입력")
    dlg(s).locator("button:has-text('저장')").click()
    done(s, "FAQ 등록", ["등록", "저장"], "FAQ_등록")
    u = Session(browser, rep, "member1", "small")
    u.login()
    u.goto("/faq")
    rep.add("[member1] 관리자가 등록한 FAQ가 앱 FAQ에 보임", q in u.page.inner_text("body"), "", u.shot("앱_FAQ"))
    u.close()
    s.goto(ADMIN_BASE + "/#/faq")
    s.page.locator(".el-table__body tr", has_text=q).locator("button:has-text('삭제')").click()
    confirm(s)
    done(s, "FAQ 삭제", ["삭제"], "FAQ_삭제")


def notice_form_only(s: Session):
    s.take_errors()
    s.goto(ADMIN_BASE + "/#/notice")
    btn = s.page.locator("button", has_text="등록").first
    btn.click()
    s.page.wait_for_timeout(800)
    visible = s.page.locator(".el-dialog__wrapper:visible").count() > 0
    s.shot("공지_입력창")
    if visible:
        dlg(s).locator("button:has-text('취소')").first.click()
    c, a = s.take_errors()
    s.report.add("[admin] 공지 등록 창 열림 (전체 푸시라 저장은 안 함)", visible and not a, "", None)


def banner(s: Session):
    s.take_errors()
    s.goto(ADMIN_BASE + "/#/banner")
    s.page.locator("button:has-text('배너 추가')").click()
    s.page.wait_for_timeout(800)
    t = f"[QA] 배너 {SUF}"
    item(s, "제목").locator("input").fill(t)
    it = item(s, "이미지 입력방식")
    if it.count():
        it.locator("label", has_text="URL").first.click()
    url = item(s, "이미지 URL")
    if url.count():
        url.locator("input").fill("https://ttwijang.kr/favicon.ico")
    pick(s, item(s, "지역 (시/도)").locator(".el-select"), "경상남도")
    pick(s, item(s, "지역 (시/군/구)").locator(".el-select"), "QA테스트구")
    pick(s, item(s, "상태").locator(".el-select"), "비활성")
    s.shot("배너_입력")
    dlg(s).locator("button:has-text('저장')").click()
    ok = done(s, "배너 등록(비활성)", ["등록", "저장"], "배너_등록")
    if ok:
        s.page.locator(".el-table__body tr", has_text=t).locator("button:has-text('삭제')").click()
        confirm(s)
        done(s, "배너 삭제", ["삭제"], "배너_삭제")


def league(s: Session):
    s.take_errors()
    s.goto(ADMIN_BASE + "/#/league")
    s.page.locator("button:has-text('리그 생성')").click()
    s.page.wait_for_timeout(800)
    name = f"[QA] 관리자 리그 {SUF}"
    item(s, "리그명").locator("input").fill(name)
    item(s, "시즌").locator("input").fill("QA")
    pick(s, item(s, "지역 (시/도)").locator(".el-select"), "경상남도")
    pick(s, item(s, "지역 (시/군/구)").locator(".el-select"), "QA테스트구")
    today = dt.date.today()
    date_in(s, item(s, "시작일").locator("input"), (today + dt.timedelta(days=30)).isoformat())
    date_in(s, item(s, "종료일").locator("input"), (today + dt.timedelta(days=60)).isoformat())
    s.shot("리그생성_입력")
    dlg(s).locator("button:has-text('저장'), button:has-text('생성')").last.click()
    ok = done(s, "리그 생성 ([QA], 테스트 지역)", ["생성", "등록", "저장"], "리그생성")
    # 종료일이 시작일보다 빠르면 막히는지
    s.page.locator("button:has-text('리그 생성')").click()
    s.page.wait_for_timeout(800)
    item(s, "리그명").locator("input").fill(name + " 잘못된기간")
    item(s, "시즌").locator("input").fill("QA")
    pick(s, item(s, "지역 (시/도)").locator(".el-select"), "경상남도")
    pick(s, item(s, "지역 (시/군/구)").locator(".el-select"), "QA테스트구")
    date_in(s, item(s, "시작일").locator("input"), (today + dt.timedelta(days=60)).isoformat())
    date_in(s, item(s, "종료일").locator("input"), (today + dt.timedelta(days=30)).isoformat())
    dlg(s).locator("button:has-text('저장'), button:has-text('생성')").last.click()
    s.page.wait_for_timeout(1500)
    still_open = s.page.locator(".el-dialog__wrapper:visible").count() > 0
    errs = s.page.locator(".el-form-item__error:visible").all_inner_texts()
    msg = s.toast(2000)
    c, a = s.take_errors()
    s.report.add("[admin] 종료일이 시작일보다 빠른 리그는 막힘", still_open or bool(a), f"{errs} {msg}", s.shot("리그_기간오류"))
    if still_open:
        dlg(s).locator("button:has-text('취소')").first.click()
    if ok:
        s.goto(ADMIN_BASE + "/#/league")
        # ⚠️ 2026-12-06 사고: 예전 선택자("tr, .league-card, div" + has_text + .last)가 페이지 전체 div에 걸려
        #    실제 리그의 삭제 버튼을 눌렀다(실서버 리그 2개 삭제 → binlog로 복구).
        #    반드시 '[QA]' 이름이 든 표의 한 줄 안에서만 누르고, 한 줄이 아니면 누르지 않는다.
        rows = s.page.locator(".el-table__body-wrapper .el-table__body tr").filter(has_text=name)
        n = rows.count()
        text = rows.first.inner_text() if n else ""
        if n != 1 or "[QA]" not in text or name not in text:
            s.report.add("[admin] 리그 삭제 — QA 리그 한 줄만 찾지 못해 누르지 않음", False, f"찾은 줄 {n}", s.shot("리그삭제_건너뜀"))
            return
        rows.first.locator("button", has_text="삭제").first.click()
        confirm(s)
        done(s, "리그 삭제 ([QA] 리그만)", ["삭제"], "리그삭제")


def report(s: Session):
    s.take_errors()
    s.goto(ADMIN_BASE + "/#/report")
    row = s.page.locator(".el-table__body tr", has_text="QA회원A").filter(has=s.page.locator("button:has-text('기각')")).first
    try:
        row.wait_for(timeout=30000)
    except Exception:
        pass
    if row.count() == 0:
        s.report.add("[admin] 신고 목록에 QA 신고 표시", False, "", s.shot("신고목록"))
        return
    s.report.add("[admin] 신고 목록에 QA 신고 표시", True, "", s.shot("신고목록"))
    row.locator("button:has-text('기각')").click()
    confirm(s)
    done(s, "신고 기각 처리", ["기각", "처리"], "신고기각")


def team_delete(s: Session):
    s.take_errors()
    s.goto(ADMIN_BASE + "/#/team/delete-requests")
    row = s.page.locator(".el-table__body tr", has_text="QA새팀").first
    try:
        row.wait_for(timeout=30000)
    except Exception:
        pass
    if row.count() == 0:
        s.report.add("[admin] 팀 삭제 요청 목록에 QA새팀", False, "", s.shot("팀삭제요청목록"))
        return
    s.shot("팀삭제요청목록")
    row.locator("button:has-text('승인')").click()
    confirm(s)
    done(s, "팀 삭제 요청 승인 (QA새팀)", ["승인", "삭제"], "팀삭제승인")


def step(rep, s, fn, *args):
    try:
        fn(s, *args)
    except Exception as e:
        rep.add(f"[admin] {fn.__name__} 진행 중 멈춤", False, str(e).split("\n")[0][:200], s.shot(fn.__name__ + "_멈춤"))


def main():
    with run("t07_admin_write") as (browser, rep):
        s = Session(browser, rep, "admin", "pc")
        rep.add("[admin] 관리자 로그인", login(s), s.page.url)
        for fn in (points, notice_form_only, banner, league, report, team_delete):
            step(rep, s, fn)
        step(rep, s, faq, browser, rep)
        step(rep, s, toggle_user, browser, rep)


if __name__ == "__main__":
    main()
