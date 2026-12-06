"""5단계: 리그
1) 팀원(member1)은 리그 참가 신청 불가(운영자만)
2) 운영자A가 모집 중 리그(참가비 1,000원 캐시) 참가 → 캐시 차감·참가 팀 표시, 두 번 참가 불가
3) 다음 주 리그 경기: 팀원(member1)·운영자A 참가 신청 → 신청 내역 리그 탭에서 member1 취소
4) 어제 리그 경기: 운영자A 3:1 제출 → 운영자B 다르게 2:2 제출(불일치 안내) → B 3:1로 수정 → 확정
5) 확정 후 운영자A가 상대팀 매너 점수 입력, 두 번 입력 불가
6) 리그 현황(순위표)에 결과 반영
"""
import sys
from common import run, Session, IDS

L, LR = IDS["league"], IDS["leagueRecruit"]
NEXT, YEST = IDS["lmNextWeek"], IDS["lmYesterday"]


def click_confirm(s: Session):
    try:
        s.page.wait_for_selector(".el-message-box", timeout=20000)
        txt = s.page.inner_text(".el-message-box__message")
        s.page.click(".el-message-box__btns .el-button--primary")
        return txt
    except Exception:
        return ""


def join_league(s: Session, expect_ok: bool, label: str):
    s.take_errors()
    s.goto(f"/league-detail/{LR}")
    btn = s.page.locator("button:has-text('참여'), button:has-text('참가'), .el-button:has-text('참여')").first
    if btn.count() == 0 or not btn.is_visible():
        s.report.add(f"[{s.who}] {label}", not expect_ok, "참가 버튼 없음" + (" — 운영자만 보이는 버튼(정상)" if not expect_ok else ""), s.shot(label))
        return
    btn_txt = btn.inner_text().strip()
    if btn.is_disabled():
        s.report.add(f"[{s.who}] {label}", not expect_ok, f"버튼 '{btn_txt}' 비활성", s.shot(label))
        return
    btn.click()
    q = click_confirm(s)
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    c, a = s.take_errors()
    ok = ("참여했습니다" in msg and not a) if expect_ok else (bool(a) or "이미" in msg or "운영자" in msg or "권한" in msg)
    s.report.add(f"[{s.who}] {label}", ok, f"버튼 '{btn_txt}' / 확인창: {q[:100]} / 토스트: {msg} {a[:1]}", s.shot(label))


def apply_league_match(s: Session, label):
    s.take_errors()
    s.goto(f"/match-detail/{NEXT}?type=league&leagueUid={L}")
    btn = s.page.locator(".apply-button-wrapper button").first
    t = btn.inner_text().strip()
    if btn.is_disabled():
        s.report.add(f"[{s.who}] {label}", False, f"버튼 '{t}' 비활성", s.shot(label))
        return
    btn.click()
    q = click_confirm(s)
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    c, a = s.take_errors()
    after = s.page.locator(".apply-button-wrapper button").first.inner_text().strip()
    s.report.add(f"[{s.who}] {label}", "완료" in msg and not a, f"버튼 '{t}' → '{after}' / 확인창: {q[:60]} / 토스트: {msg} {a[:1]}", s.shot(label))


def cancel_league_app(s: Session):
    s.take_errors()
    s.goto("/my-applications")
    s.page.locator("button:has-text('리그')").first.click()
    s.page.wait_for_timeout(1500)
    btn = s.page.locator("button:has-text('취소')").first
    if btn.count() == 0:
        s.report.add(f"[{s.who}] 신청 내역(리그 탭)에서 리그 경기 신청 취소", False, "취소 버튼 없음", s.shot("리그신청취소_버튼없음"))
        return
    s.shot("리그신청내역")
    btn.click()
    q = click_confirm(s)
    msg = s.toast()
    c, a = s.take_errors()
    s.report.add(f"[{s.who}] 신청 내역(리그 탭)에서 리그 경기 신청 취소", "취소" in msg and not a, f"확인창: {q[:60]} / 토스트: {msg} {a[:1]}", s.shot("리그신청취소"))


def submit_score(s: Session, home: int, away: int, label: str, expect_text=None):
    s.take_errors()
    s.goto(f"/match-detail/{YEST}?type=league&leagueUid={L}")
    btn = s.page.locator("button:has-text('점수 입력'), button:has-text('점수 수정')").first
    if btn.count() == 0:
        s.report.add(f"[{s.who}] {label}", False, "점수 입력 버튼 없음", s.shot(label + "_버튼없음"))
        return
    btn.click()
    s.page.wait_for_timeout(800)
    dlg = s.page.locator(".el-dialog__wrapper:visible .el-dialog").first
    vals = dlg.locator(".score-value")
    minus = dlg.locator("button:has(i.el-icon-minus)")
    plus = dlg.locator("button:has(i.el-icon-plus)")
    for idx, target in ((0, home), (1, away)):
        for _ in range(10):
            cur = int(vals.nth(idx).inner_text().strip() or 0)
            if cur == target:
                break
            (plus if cur < target else minus).nth(idx).click()
    s.shot(label + "_입력")
    dlg.locator("button.el-button--primary").last.click()
    msg = s.toast()
    s.page.wait_for_timeout(2000)
    c, a = s.take_errors()
    body = s.page.inner_text("body")
    ok = not a and ("제출" in msg or "확정" in msg)
    if expect_text:
        ok = ok and expect_text in body
    s.report.add(f"[{s.who}] {label} ({home}:{away})", ok, f"토스트: {msg} {a[:1]}" + (f" / '{expect_text}' 표시 {expect_text in body}" if expect_text else ""), s.shot(label))


def manner(s: Session):
    s.take_errors()
    s.goto(f"/match-detail/{YEST}?type=league&leagueUid={L}")
    btn = s.page.locator(".apply-button-wrapper button:has-text('매너점수 입력')")
    if btn.count() == 0:
        s.report.add(f"[{s.who}] 확정 후 '매너점수 입력' 버튼", False, s.page.locator(".apply-button-wrapper").inner_text().strip(), s.shot("매너_버튼없음"))
        return
    btn.click()
    s.page.wait_for_timeout(800)
    dlg = s.page.locator(".el-dialog__wrapper:visible .el-dialog").first
    stars = dlg.locator("[class*=star]")
    if stars.count():
        stars.nth(min(3, stars.count() - 1)).click()
    s.shot("매너_입력")
    dlg.locator("button.el-button--primary").last.click()
    msg = s.toast()
    s.page.wait_for_timeout(1500)
    c, a = s.take_errors()
    s.report.add(f"[{s.who}] 리그 상대팀 매너 점수 입력", "기록" in msg and not a, f"토스트: {msg} {a[:1]}", s.shot("매너_후"))
    s.goto(f"/match-detail/{YEST}?type=league&leagueUid={L}")
    again = s.page.locator(".apply-button-wrapper button:has-text('매너점수 입력')").count()
    s.report.add(f"[{s.who}] 매너 점수는 한 번만(버튼 사라짐)", again == 0, "", s.shot("매너_재입력"))


def standings(s: Session):
    s.take_errors()
    s.goto(f"/league-status?leagueUid={L}")
    body = s.page.inner_text("body")
    c, a = s.take_errors()
    s.report.add(f"[{s.who}] 리그 현황(순위표)에 경기 결과 반영", "QA테스트A" in body and not a, f"{a[:1]}", s.shot("리그현황"))


def cash(s: Session, must):
    s.goto("/cash-history")
    body = s.page.inner_text("body")
    s.report.add(f"[{s.who}] 캐시 내역에 리그 참가비 1,000원 차감", must in body, "", s.shot("캐시내역_리그"))


def main(device="small"):
    with run(f"t05_league_{device}") as (browser, rep):
        o1 = Session(browser, rep, "owner1", device)
        o2 = Session(browser, rep, "owner2", device)
        m1 = Session(browser, rep, "member1", device)
        for s in (o1, o2, m1):
            s.login()

        join_league(m1, False, "팀원은 리그 참가 신청 불가")
        join_league(o1, True, "운영자A 모집 중 리그 참가(1,000원)")
        cash(o1, "1,000")
        join_league(o1, False, "같은 리그 두 번 참가 불가")

        apply_league_match(m1, "팀원 다음 주 리그 경기 참가 신청")
        apply_league_match(o1, "운영자A 다음 주 리그 경기 참가 신청")
        cancel_league_app(m1)

        submit_score(o1, 3, 1, "운영자A 어제 리그 경기 점수 제출")
        submit_score(o2, 2, 2, "운영자B 다른 점수 제출(불일치)")
        submit_score(o2, 3, 1, "운영자B 점수 수정 → 일치하면 확정", expect_text="3")
        manner(o1)
        standings(m1)


if __name__ == "__main__":
    main(*(sys.argv[1:2] or ["small"]))
