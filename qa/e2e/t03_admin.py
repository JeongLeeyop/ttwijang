"""3단계: 관리자 화면 전체 열람 (PC 크기) — 조회만, 정산 지급 등 버튼은 누르지 않음
- 일반 회원 계정으로 관리자 로그인 시 거절되는지
- 관리자 메뉴 전부 열어서 API 오류·콘솔 오류·빈 화면 확인
- 회원 검색: QA 계정 이메일로 검색되는지
"""
import sys
from common import run, Session, ADMIN_BASE, ACCOUNTS, PW, IDS

PAGES = [
    ("대시보드", "/dashboard"), ("회원 관리", "/user"), ("리그 관리", "/league"),
    ("리그 상세(QA)", f"/league/teams/{IDS['league']}"), ("공지사항", "/notice"), ("FAQ", "/faq"),
    ("배너", "/banner"), ("구단주(스폰서)", "/sponsor"), ("스폰서 수수료", "/sponsor/fee"),
    ("팀 광고 배너", "/sponsor/team-banner"), ("신고 관리", "/report"), ("팀 삭제 요청", "/team/delete-requests"),
    ("지역 관리", "/region"), ("정산(조회만)", "/settlement"), ("설정", "/config"), ("설정-세부", "/config/setting"),
    ("만료 캐시", "/config/cash-expired"),
]


def admin_login(s: Session, who):
    s.goto(ADMIN_BASE + "/#/login", wait=0.8)
    s.page.fill("#username", ACCOUNTS[who])
    s.page.fill("#password", PW)
    s.page.click("button.login-submit")
    s.page.wait_for_timeout(2500)
    return "login" not in s.page.url


def main():
    with run("t03_admin_pc") as (browser, rep):
        # 일반 회원은 관리자 로그인 불가
        u = Session(browser, rep, "member1", "pc")
        ok = not admin_login(u, "member1")
        rep.add("[member1] 일반 회원은 관리자 로그인 거절", ok, u.page.url + " / " + u.toast(2000), u.shot("관리자_로그인_거절"))
        u.close()

        a = Session(browser, rep, "admin", "pc")
        ok = admin_login(a, "admin")
        rep.add("[admin] 관리자 로그인", ok, a.page.url, a.shot("관리자_로그인"))
        if not ok:
            return
        for label, path in PAGES:
            a.visit(label, ADMIN_BASE + "/#" + path)

        # 회원 검색
        a.take_errors()
        a.goto(ADMIN_BASE + "/#/user")
        inp = a.page.locator("input[placeholder*='검색'], .el-input__inner").first
        try:
            inp.fill("qa.free")
            inp.press("Enter")
            a.page.wait_for_timeout(1500)
            btn = a.page.locator("button:has-text('검색')")
            if btn.count():
                btn.first.click()
                a.page.wait_for_timeout(1500)
        except Exception as e:
            rep.add("[admin] 회원 검색 입력", False, str(e)[:120])
        body = a.page.inner_text("body")
        c, ae = a.take_errors()
        rep.add("[admin] 회원 검색 'qa.free' → QA무소속 표시", "QA무소속" in body and not ae, " ".join(ae[:2]), a.shot("회원검색"))


if __name__ == "__main__":
    main()
