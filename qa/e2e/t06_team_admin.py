"""6단계: 팀 관리 + 기타 사용자 기능 (카드 결제 없음)
- 운영자A: 팀 프로필 수정, 팀원 모집 공고 등록
- 신고·차단: 운영자A 글 → 팀원 신고 → 차단 → 마이페이지에서 차단 해제
- 팀원 탈퇴 신청 → 운영자A 승인
- 운영자B → 팀원B 위임 → 새 운영자가 이전 운영자 강제 탈퇴
- 무소속: 새 팀 만들기(이름→마크→정보→지역→완료) → 팀 삭제 요청
- 무소속: 팀A 후원 1,000원(캐시)
- 프로필 수정(이름)
- 탈퇴용 계정: 회원 탈퇴
"""
import os
import sys
import time
from common import run, Session, IDS

A, B = IDS["teamA"], IDS["teamB"]
HERE = os.path.dirname(os.path.abspath(__file__))
MARK = os.path.join(HERE, "qa-e2e-mark.png")
SUF = time.strftime("%H%M")


def confirm(s: Session, timeout=20000):
    try:
        s.page.wait_for_selector(".el-message-box", timeout=timeout)
        t = s.page.inner_text(".el-message-box__message")
        s.page.click(".el-message-box__btns .el-button--primary")
        return t
    except Exception:
        return ""


def result(s: Session, label, ok_words, shot, extra=""):
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    c, a = s.take_errors()
    ok = any(w in msg for w in ok_words) and not a
    s.report.add(f"[{s.who}] {label}", ok, f"{extra} 토스트: {msg} {a[:2]}".strip(), s.shot(shot))
    return ok


def el_select(s: Session, select_locator, option_text):
    select_locator.click()
    s.page.wait_for_timeout(500)
    s.page.locator(".el-select-dropdown__item:visible", has_text=option_text).first.click()
    s.page.wait_for_timeout(500)


def profile_edit_team(s: Session):
    s.take_errors()
    s.goto(f"/team-profile-edit?teamUid={A}")
    val = f"QA 수정구장 {SUF}"
    s.page.fill("input[placeholder='ex) 진주종합경기장 풋살장']", val)
    s.page.click("button.submit-button")
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    c, a = s.take_errors()
    s.goto(f"/team-profile-edit?teamUid={A}")
    saved = s.page.input_value("input[placeholder='ex) 진주종합경기장 풋살장']")
    s.report.add(f"[{s.who}] 팀 프로필 수정(홈 구장) → 다시 열면 반영", saved == val and not a, f"토스트: {msg} / 저장값 '{saved}' {a[:1]}", s.shot("팀프로필수정"))


def recruitment(s: Session):
    s.take_errors()
    s.goto("/recruitment-create")
    for sel in (".feature-tag, button.tag-button", ".day-button", ".time-button"):
        pass
    # 1단계: 각 묶음의 첫 버튼
    for grp in s.page.locator(".form-section, .form-group").all():
        btns = grp.locator("button:not(.next-button)")
        if btns.count():
            btns.first.click()
    selects = s.page.locator(".el-select")
    if selects.count() >= 2:
        # 팀 지역이 미리 채워져 있으면 그대로. 지역 목록이 열리는지만 확인
        selects.nth(1).click()
        s.page.wait_for_timeout(800)
        n = s.page.locator(".el-select-dropdown__item:visible").count()
        s.report.add(f"[{s.who}] 모집 공고 '지역' 선택창에 목록 표시", n > 0, f"항목 {n}개", s.shot("모집공고_지역목록"))
        s.page.keyboard.press("Escape")
    s.shot("모집공고_1단계")
    s.page.locator("button.next-button").first.click()
    s.page.wait_for_timeout(800)
    for grp in s.page.locator(".form-section, .form-group").all():
        btns = grp.locator("button:not(.next-button)")
        if btns.count():
            btns.first.click()
    s.shot("모집공고_2단계")
    s.page.locator("button.next-button").first.click()
    s.page.wait_for_timeout(800)
    s.page.locator("textarea").first.fill("[QA] 팀원 모집 공고 테스트")
    s.shot("모집공고_3단계")
    s.page.locator("button", has_text="등록").last.click()
    result(s, "팀원 모집 공고 등록", ["등록"], "모집공고_완료")
    s.goto("/team-recruit")
    body = s.page.inner_text("body")
    s.report.add(f"[{s.who}] 팀원 모집 목록에 팀A 공고 표시", "QA테스트A" in body, "", s.shot("모집목록"))


def write_post(s: Session, title):
    s.take_errors()
    s.goto("/team/qa-team-a")
    s.page.click(".community-write-btn")
    s.page.fill(".write-input", title)
    s.page.fill(".write-textarea", "신고·차단 테스트용 글")
    s.page.click(".write-submit-btn")
    result(s, "게시글 작성(신고 테스트용)", ["등록"], "신고용글")


def report_and_block(s: Session, title, block_title):
    s.take_errors()
    s.goto("/team/qa-team-a")
    post = s.page.locator(".post-item, .community-post, div[class*=post]").filter(has_text=title).first
    rep = post.locator(".post-action-btn", has_text="신고").first
    if rep.count() == 0:
        s.report.add(f"[{s.who}] 남의 글에 '신고' 버튼", False, "", s.shot("신고버튼없음"))
        return
    rep.click()
    s.page.wait_for_timeout(800)
    dlg = s.page.locator(".el-dialog__wrapper:visible .el-dialog").first
    dlg.locator(".el-radio").first.click()
    ta = dlg.locator("textarea")
    if ta.count():
        ta.first.fill("[QA] 신고 테스트")
    s.shot("신고창")
    dlg.locator("button.el-button--primary, button.el-button--danger").last.click()
    result(s, "게시글 신고", ["신고"], "신고후")

    s.goto("/team/qa-team-a")
    post = s.page.locator("div[class*=post]").filter(has_text=block_title).first
    blk = post.locator(".post-action-btn", has_text="차단").first
    if blk.count() == 0:
        s.report.add(f"[{s.who}] 차단 버튼", False, "", s.shot("차단버튼없음"))
        return
    blk.click()
    confirm(s)
    msg = s.toast()
    s.page.wait_for_timeout(2000)
    still = s.page.locator(".post-content-text", has_text=block_title).count()
    c, a = s.take_errors()
    s.report.add(f"[{s.who}] 작성자 차단 → 그 사람 글이 안 보임", still == 0 and not a, f"토스트: {msg} / 남은 글 {still} {a[:1]}", s.shot("차단후"))

    s.goto("/mypage")
    s.page.locator("text=차단").first.click()
    s.page.wait_for_timeout(1000)
    unb = s.page.locator("button:has-text('차단 해제')").first
    if unb.count() == 0:
        s.report.add(f"[{s.who}] 마이페이지 차단 목록에서 해제", False, "해제 버튼 없음", s.shot("차단목록"))
        return
    s.shot("차단목록")
    unb.click()
    confirm(s, timeout=3000)
    result(s, "마이페이지에서 차단 해제", ["해제"], "차단해제")


def leave_request(s: Session):
    s.take_errors()
    s.goto("/mypage")
    item = s.page.locator(".leave-team-item")
    if item.count() == 0:
        s.report.add(f"[{s.who}] 마이페이지 '팀 탈퇴' 메뉴", False, "", s.shot("팀탈퇴메뉴없음"))
        return
    item.click()
    q = confirm(s)
    result(s, "팀 탈퇴 신청", ["탈퇴 신청"], "팀탈퇴신청", f"확인창: {q[:50]} /")


def approve_leave(s: Session, name):
    s.take_errors()
    s.goto(f"/pending-manage?teamUid={A}")
    btn = s.page.locator("div", has_text=name).locator("button:has-text('승인')").last
    if btn.count() == 0:
        s.report.add(f"[{s.who}] 탈퇴 신청 목록에 {name}", False, "", s.shot("탈퇴승인_없음"))
        return
    s.shot("탈퇴신청목록")
    btn.click()
    confirm(s)
    result(s, f"{name} 팀 탈퇴 승인", ["승인", "탈퇴"], "탈퇴승인")


def delegate(s: Session, to_name):
    s.take_errors()
    s.goto(f"/team-settings?teamUid={B}")
    s.page.click("text=위임자 선택")
    s.page.wait_for_timeout(800)
    s.page.locator(".el-dialog__wrapper:visible").locator(f"text={to_name}").first.click()
    s.page.wait_for_timeout(500)
    s.shot("위임_선택")
    s.page.locator(".el-dialog__wrapper:visible button:has-text('위임하기')").click()
    confirm(s, timeout=3000)
    result(s, f"운영자 위임 → {to_name}", ["위임"], "위임후")


def kick(s: Session, name):
    s.take_errors()
    s.goto(f"/team-member-fee?teamUid={B}")
    row = s.page.locator("div", has_text=name).locator("button.kick-button").last
    if row.count() == 0:
        s.report.add(f"[{s.who}] 회비·회원 관리에서 {name} 강제 탈퇴 버튼", False, "", s.shot("강퇴버튼없음"))
        return
    row.click()
    confirm(s)
    result(s, f"{name} 강제 탈퇴", ["탈퇴", "처리"], "강퇴후")


def create_team(s: Session):
    s.take_errors()
    s.goto("/create-team")
    s.page.fill("input[placeholder='팀 이름을 입력하세요.']", f"QA새팀{SUF}")
    s.page.fill("input[placeholder='팀 코드를 입력하세요.']", f"qa-new-{SUF}")
    s.page.fill("input[placeholder*='은행명']", "국민은행")
    s.page.fill("input[placeholder='계좌번호']", "00000000000")
    s.page.click("button.submit-button")
    s.page.wait_for_timeout(2000)
    s.page.set_input_files(".team-mark-upload input[type=file]", MARK)
    s.page.wait_for_timeout(800)
    s.shot("팀생성_마크")
    s.page.click("button.submit-button")
    s.page.wait_for_url("**/team-info", timeout=60000)
    for grp in s.page.locator(".form-group").all():
        b = grp.locator("button:not(.submit-button)")
        if b.count():
            b.first.click()
    s.shot("팀생성_정보")
    s.page.locator("button", has_text="다 음").last.click()
    s.page.wait_for_url("**/team-location", timeout=30000)
    sel = s.page.locator(".el-select")
    el_select(s, sel.nth(0), "경상남도")
    el_select(s, sel.nth(1), "QA테스트구")
    s.page.fill("input[placeholder='ex) 진주종합경기장 풋살장']", "QA 새팀구장")
    s.shot("팀생성_지역")
    s.page.locator("button", has_text="다 음").last.click()
    try:
        s.page.wait_for_url("**/team-complete", timeout=60000)
        ok = True
    except Exception:
        ok = False
    c, a = s.take_errors()
    s.report.add(f"[{s.who}] 새 팀 만들기(이름→마크→정보→지역→완료)", ok and not a, f"{s.page.url} {a[:2]}", s.shot("팀생성_완료"))


def request_delete(s: Session):
    s.take_errors()
    s.goto("/team-settings")
    s.page.click("text=팀 삭제하기")
    s.page.wait_for_timeout(800)
    s.shot("팀삭제_요청창")
    s.page.locator(".el-dialog__wrapper:visible button:has-text('삭제 요청')").click()
    result(s, "팀 삭제 요청", ["요청"], "팀삭제요청")


def sponsor(s: Session):
    s.take_errors()
    s.goto("/sponsor-apply")
    sel = s.page.locator(".el-select").first
    sel.click()
    s.page.keyboard.type("QA테스트A")
    s.page.wait_for_timeout(2500)
    s.page.locator(".el-select-dropdown__item:visible", has_text="QA테스트A").first.click()
    s.page.fill("input[placeholder='금액을 입력하세요 (1,000원 단위)']", "1000")
    s.page.fill("textarea[placeholder='응원 메시지를 남겨보세요'], input[placeholder='응원 메시지를 남겨보세요']", "[QA] 응원합니다")
    s.shot("후원_입력")
    s.page.locator("button.submit-btn").click()
    q = confirm(s, timeout=8000)
    result(s, "팀A 1회 후원 1,000원(캐시)", ["후원", "완료"], "후원후", f"확인창: {q[:60]} /")


def profile_edit(s: Session):
    s.take_errors()
    s.goto("/profile-edit")
    s.page.fill("input[placeholder='이름을 입력하세요.']", "QA회원수정")
    s.page.locator("button", has_text="저장").last.click() if s.page.locator("button", has_text="저장").count() else s.page.locator(".save-button, .submit-button").first.click()
    result(s, "내 프로필 수정(이름)", ["수정", "저장"], "프로필수정")


def withdraw(s: Session):
    s.take_errors()
    s.goto("/mypage")
    s.page.click(".withdraw-item")
    s.page.wait_for_timeout(800)
    dlg = s.page.locator(".el-dialog__wrapper:visible")
    ta = dlg.locator("textarea")
    if ta.count():
        ta.first.fill("[QA] 탈퇴 테스트")
    dlg.locator(".withdraw-agree").click()
    s.shot("회원탈퇴_창")
    dlg.locator("button:has-text('탈퇴하기')").click()
    confirm(s, timeout=3000)
    msg = s.toast()
    s.page.wait_for_timeout(2500)
    c, a = s.take_errors()
    s.report.add(f"[{s.who}] 회원 탈퇴 → 로그아웃", not a and ("login" in s.page.url or "탈퇴" in msg), f"{s.page.url} 토스트: {msg} {a[:1]}", s.shot("회원탈퇴후"))


def step(rep, fn, *args):
    try:
        fn(*args)
    except Exception as e:
        who = args[0].who if args and hasattr(args[0], "who") else "?"
        rep.add(f"[{who}] {fn.__name__} 진행 중 멈춤", False, str(e).split("\n")[0][:200], args[0].shot(fn.__name__ + "_멈춤") if args else None)


def main(device="small"):
    with run(f"t06_team_{device}") as (browser, rep):
        o1, o2 = Session(browser, rep, "owner1", device), Session(browser, rep, "owner2", device)
        m1, m2 = Session(browser, rep, "member1", device), Session(browser, rep, "member2", device)
        free, lv = Session(browser, rep, "free", device), Session(browser, rep, "leave", device)
        for s in (o1, o2, m1, m2, free, lv):
            s.login()
        title, block_title = f"[QA] 신고글 {SUF}", f"[QA] 차단글 {SUF}"
        step(rep, profile_edit_team, o1)
        step(rep, recruitment, o1)
        step(rep, write_post, o1, title)
        step(rep, write_post, o1, block_title)
        step(rep, report_and_block, m1, title, block_title)
        step(rep, leave_request, m1)
        step(rep, approve_leave, o1, "QA회원A")
        step(rep, delegate, o2, "QA회원B")
        step(rep, kick, m2, "QA운영자B")
        step(rep, create_team, free)
        step(rep, request_delete, free)
        step(rep, sponsor, lv)
        step(rep, profile_edit, m2)
        step(rep, withdraw, lv)


if __name__ == "__main__":
    main(*(sys.argv[1:2] or ["small"]))
