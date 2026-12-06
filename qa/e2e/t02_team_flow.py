"""2단계: 팀 가입 흐름 + 팀 게시판 (실제로 눌러서 진행)
1) 무소속(free)이 팀 B(가입비 3,000원)에 가입 신청 → 운영자 B 승인 → free가 캐시로 가입비 결제 → 팀원 확정
2) 탈퇴예정(leave)이 팀 A(가입비 없음)에 가입 신청 → 운영자 A 승인 → 바로 팀원
3) 팀원(member1)이 긴 글 작성 → 운영자(owner1) 댓글 → 화면 넘침/줄바꿈 확인
4) 연타 방지: 가입 신청 버튼 두 번 눌러도 신청 1건
"""
import sys
from common import run, Session, IDS

A, B = IDS["teamA"], IDS["teamB"]
LONG = "긴글테스트" + "가나다라마바사아자차카타파하" * 12 + " https://ttwijang.kr/aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"


def apply_join(s: Session, team_uid, label):
    s.take_errors()
    s.goto(f"/team-recruit-detail/{team_uid}")
    btn = s.page.locator("button.apply-button")
    if btn.count() == 0:
        s.report.add(f"[{s.who}] {label} 가입 신청 버튼", False, "버튼 없음", s.shot(label + "_nobtn"))
        return False
    btn.click()
    box = s.page.locator(".el-message-box").first
    box.wait_for(timeout=4000)
    confirm_text = s.page.inner_text(".el-message-box__message")
    s.shot(label + "_확인창")
    s.page.click(".el-message-box__btns .el-button--primary")
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    btn_text = btn.inner_text().strip()
    c, a = s.take_errors()
    ok = ("완료" in msg or "대기" in btn_text) and not a
    s.report.add(f"[{s.who}] {label} 가입 신청", ok, f"확인창: {confirm_text[:80]} / 토스트: {msg} / 버튼: {btn_text} {a[:2]}", s.shot(label))
    # 연타·재신청 방지: 버튼이 비활성화되어야 함
    disabled = btn.is_disabled()
    s.report.add(f"[{s.who}] {label} 신청 후 버튼 잠김(중복 신청 방지)", disabled, btn_text)
    return ok


def approve(s: Session, team_uid, user_name_part, label):
    s.take_errors()
    s.goto(f"/pending-manage?teamUid={team_uid}")
    card = s.page.locator(f"text={user_name_part}").first
    if card.count() == 0:
        s.report.add(f"[{s.who}] {label} 대기 목록에 신청자 표시", False, "신청자 없음", s.shot(label + "_none"))
        return False
    s.shot(label + "_대기목록")
    # 해당 신청자 카드 안의 '승인' 버튼
    row = s.page.locator("div", has=s.page.locator(f"text={user_name_part}")).filter(has=s.page.locator("button:has-text('승인')")).last
    row.locator("button:has-text('승인')").first.click()
    s.confirm_box(True)
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    c, a = s.take_errors()
    # 토스트에도 이름이 들어가므로 카드 목록 기준으로 본다
    still = s.page.locator("button:has-text('승인')").count()
    ok = not a and ("대기 중인 신청이 없습니다" in s.page.inner_text("body") or still == 0)
    s.report.add(f"[{s.who}] {label} 승인", ok, f"토스트: {msg} / 남은 표시 {still} {a[:2]}", s.shot(label))
    return ok


def pay_join_fee(s: Session):
    s.take_errors()
    s.goto("/team-fee-manage")
    s.shot("가입비_결제_전")
    btn = s.page.locator("button:has-text('캐시로 결제')")
    if btn.count() == 0:
        s.report.add(f"[{s.who}] 가입비 '캐시로 결제' 버튼", False, s.page.inner_text("body")[:200], s.shot("가입비_버튼없음"))
        return False
    bal_before = s.page.inner_text("body")
    btn.first.click()
    # 확인창이 있으면 수락
    s.confirm_box(True, timeout=3000)
    msg = s.toast()
    s.page.wait_for_timeout(2000)
    c, a = s.take_errors()
    body = s.page.inner_text("body")
    ok = not a and ("결제완료" in body or "완료" in msg or "가입" in msg)
    s.report.add(f"[{s.who}] 가입비 3,000원 캐시 결제", ok, f"토스트: {msg} {a[:2]}", s.shot("가입비_결제_후"))
    # 캐시 내역에 차감 기록
    s.goto("/cash-history")
    h = s.page.inner_text("body")
    s.report.add(f"[{s.who}] 캐시 내역에 가입비 차감 표시", ("3,000" in h), "", s.shot("캐시내역_가입비"))
    return ok


def check_member(s: Session, team_code, team_name):
    s.take_errors()
    s.goto(f"/team/{team_code}")
    body = s.page.inner_text("body")
    ok = team_name in body and s.page.locator(".community-write-btn").count() > 0
    s.report.add(f"[{s.who}] {team_name} 팀원으로 표시(글쓰기 버튼 보임)", ok, "", s.shot(f"{team_name}_팀원확인"))


def post_and_comment(writer: Session, commenter: Session):
    writer.take_errors()
    writer.goto("/team/qa-team-a")
    writer.page.click(".community-write-btn")
    writer.page.wait_for_selector(".write-modal-sheet", timeout=4000)
    writer.page.fill(".write-input", "[QA] 긴 글 테스트")
    writer.page.fill(".write-textarea", LONG + "\n둘째 줄\n셋째 줄")
    writer.shot("글쓰기_모달")
    # 모달이 화면 안에 들어오는지
    box = writer.page.locator(".write-modal-sheet").bounding_box()
    vw = writer.page.viewport_size["width"]
    writer.report.add(f"[{writer.who}] 글쓰기 창이 화면 너비 안", box and box["x"] >= -1 and box["x"] + box["width"] <= vw + 1, str(box))
    # 등록 버튼 연타
    btn = writer.page.locator(".write-submit-btn")
    btn.click()
    try:
        btn.click(timeout=500)
    except Exception:
        pass
    msg = writer.toast()
    writer.page.wait_for_timeout(2000)
    c, a = writer.take_errors()
    n = writer.page.locator(".post-content-text:has-text('[QA] 긴 글 테스트')").count()
    writer.report.add(f"[{writer.who}] 게시글 등록 (연타해도 1건)", n == 1 and not a, f"토스트: {msg} / 표시 {n}건 {a[:2]}", writer.shot("게시글_등록후"))
    issues = writer.layout_check()
    writer.report.add(f"[{writer.who}] 긴 글이 화면 밖으로 안 나감", not issues, "; ".join(issues))

    commenter.take_errors()
    commenter.goto("/team/qa-team-a")
    post = commenter.page.locator(".post-content-text:has-text('[QA] 긴 글 테스트')").first
    if post.count() == 0:
        commenter.report.add(f"[{commenter.who}] 게시글 보임", False, "", commenter.shot("게시글없음"))
        return
    post.click()
    commenter.page.wait_for_timeout(1200)
    inp = commenter.page.locator(".comment-input").first
    inp.fill("[QA] 댓글 " + "길게" * 40)
    commenter.page.locator(".comment-submit-btn").first.click()
    msg = commenter.toast(2500)
    commenter.page.wait_for_timeout(1500)
    c, a = commenter.take_errors()
    body = commenter.page.inner_text("body")
    issues = commenter.layout_check()
    commenter.report.add(f"[{commenter.who}] 댓글 작성", "[QA] 댓글" in body and not a and not issues,
                         f"{msg} {a[:2]} {'; '.join(issues)}", commenter.shot("댓글_작성후"))


def main(device="small"):
    with run(f"t02_team_{device}") as (browser, rep):
        free = Session(browser, rep, "free", device)
        leave = Session(browser, rep, "leave", device)
        o1 = Session(browser, rep, "owner1", device)
        o2 = Session(browser, rep, "owner2", device)
        m1 = Session(browser, rep, "member1", device)
        for s in (free, leave, o1, o2, m1):
            s.login()

        apply_join(free, B, "팀B")
        apply_join(leave, A, "팀A")
        approve(o2, B, "QA무소속", "팀B 운영자 → free")
        approve(o1, A, "QA탈퇴", "팀A 운영자 → leave")
        pay_join_fee(free)
        check_member(free, "qa-team-b", "QA테스트B")
        check_member(leave, "qa-team-a", "QA테스트A")
        post_and_comment(m1, o1)


if __name__ == "__main__":
    main(*(sys.argv[1:2] or ["small"]))
