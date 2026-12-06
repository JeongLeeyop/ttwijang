"""1단계: 역할별로 모든 주요 화면을 열어 본다 (작은 폰 360px + 아이폰)
- 오류 응답(4xx/5xx), 콘솔 오류, 빈 화면, 가로 넘침, 잘려서 스크롤 안 되는 화면을 자동 점검
- 데이터를 바꾸는 동작은 하지 않는다(조회만)
"""
import sys
from common import run, Session, IDS

A, B = IDS["teamA"], IDS["teamB"]

PUBLIC = [
    ("로그인 첫 화면", "/login", None),
    ("이메일 로그인", "/email-login", "이메일"),
    ("아이디 찾기", "/find-id", None),
    ("비밀번호 찾기", "/find-password", None),
    ("회원가입", "/register", None),
    ("이용약관", "/terms", None),
    ("개인정보처리방침", "/privacy", None),
    ("환불정책", "/refund-policy", None),
    ("서비스 안내", "/service-info", None),
    ("사업자 정보", "/business-info", None),
    ("이용 가이드", "/guide", None),
    ("회사 소개", "/about", None),
    ("계정 삭제 안내", "/account-delete", None),
]

MEMBER = [
    ("홈", "/", None),
    ("매치 목록", "/match", None),
    ("리그", "/league", None),
    ("리그 게스트", "/league-guest", None),
    ("마이페이지", "/mypage", None),
    ("내 팀 페이지", "/team", None),
    ("팀 A 페이지(코드)", "/team/qa-team-a", "QA테스트A"),
    ("팀 B 페이지(코드)", "/team/qa-team-b", "QA테스트B"),
    ("없는 팀 주소", "/team/zz-none-team", None),
    ("캘린더", "/calendar", None),
    ("어제 친선 매치 상세", f"/match-detail/{IDS['matchYesterday']}", None),
    ("리그 상세", f"/league-detail/{IDS['league']}", "[QA] 테스트 리그"),
    ("참가 신청 리그 상세", f"/league-detail/{IDS['leagueRecruit']}", "[QA] 참가 신청 리그"),
    ("리그 현황", f"/league-status?leagueUid={IDS['league']}", None),
    ("리그 일정", f"/league-schedule?leagueUid={IDS['league']}", None),
    ("리그 경기 상세(다음 주)", f"/match-detail/{IDS['lmNextWeek']}?type=league&leagueUid={IDS['league']}", None),
    ("리그 참가 팀", "/league-teams", None),
    ("팀원 모집 목록", "/team-recruit", None),
    ("신청 내역", "/my-applications", None),
    ("캐시 내역", "/cash-history", None),
    ("캐시 충전", "/cash-charge", None),
    ("캐시 환불", "/cash-refund", None),
    ("공지사항", "/notice", None),
    ("FAQ", "/faq", None),
    ("프로필 수정", "/profile-edit", None),
    ("회비 관리", "/team-fee-manage", None),
    ("광고 신청", "/sponsor-apply", None),
]

OWNER = [
    ("팀 설정", f"/team-settings?teamUid={A}", None),
    ("팀 프로필 수정", f"/team-profile-edit?teamUid={A}", None),
    ("팀 대시보드", f"/team-dashboard?teamUid={A}", None),
    ("팀원 회비 현황", f"/team-member-fee?teamUid={A}", None),
    ("가입 대기 관리", f"/pending-manage?teamUid={A}", None),
    ("매치 만들기", f"/match-create?teamUid={A}", None),
    ("게스트 모집 만들기", f"/guest-recruit?teamUid={A}", None),
    ("팀원 모집 공고 작성", "/recruitment-create", None),
]


def main(device):
    with run(f"t01_pages_{device}") as (browser, rep):
        # 비로그인
        s = Session(browser, rep, "guest", device)
        s.who = "guest"
        for label, path, txt in PUBLIC:
            s.visit(label, path, txt, ignore_api=("401",))
        # 로그인 필요 화면을 비로그인으로 열기
        for label, path in [("비로그인 마이페이지", "/mypage"), ("비로그인 캐시 충전", "/cash-charge")]:
            s.take_errors()
            s.goto(path)
            ok = "login" in s.page.url
            rep.add(f"[guest] {label} → 로그인으로 이동", ok, s.page.url, s.shot(label))
        s.close()

        # 일반 회원 (팀 A 회원)
        m = Session(browser, rep, "member1", device)
        if m.login():
            for label, path, txt in MEMBER:
                m.visit(label, path, txt)
            # 회원이 운영자 화면에 들어가면 막혀야 한다
            m.take_errors()
            m.goto(f"/team-settings?teamUid={A}")
            body = m.page.inner_text("body")
            rep.add("[member1] 팀원이 팀 설정 화면 접근", ("운영자" in body or "권한" in body or "/team-settings" not in m.page.url),
                    m.page.url, m.shot("member_team_settings"))
        m.close()

        # 팀 운영자
        o = Session(browser, rep, "owner1", device)
        if o.login():
            for label, path, txt in OWNER:
                o.visit(label, path, txt)
            o.visit("팀원 상세(팀 B 운영자 아님)", f"/member-detail/qa000000-0000-0000-0000-00000000u003?teamUid={A}", None)
        o.close()

        # 무소속
        f = Session(browser, rep, "free", device)
        if f.login():
            f.visit("무소속 홈", "/", None)
            f.visit("무소속 내 팀", "/team", None)
            f.visit("무소속 팀 만들기", "/create-team", None)
        f.close()


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "small")
