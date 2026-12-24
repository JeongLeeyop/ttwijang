"""뛰장 실서버 E2E 공통 도우미 (Playwright, Python)

- 휴대폰 화면 크기로 브라우저를 띄우고 계정별 로그인 상태를 따로 유지한다.
- 단계마다 결과(✅/❌)와 캡처를 남기고, 끝나면 report.md로 정리한다.
- 콘솔 오류, 4xx/5xx API 응답, 가로 넘침(화면이 옆으로 밀림)을 자동으로 잡는다.
"""
import json
import os
import re
import time
from contextlib import contextmanager

from playwright.sync_api import sync_playwright, Page, BrowserContext

BASE = os.environ.get("QA_BASE", "https://ttwijang.kr")
ADMIN_BASE = os.environ.get("QA_ADMIN_BASE", "https://ttwijang.kr/adm")
PW = "Qatest1234!"
REGION = "4899"  # 경상남도 > QA테스트구 (seed)
OUT = os.environ.get("QA_OUT", os.path.join(os.path.dirname(__file__), "out"))

ACCOUNTS = {
    "admin": "qa.admin@ttwijang.test",
    "owner1": "qa.owner1@ttwijang.test",
    "member1": "qa.member1@ttwijang.test",
    "owner2": "qa.owner2@ttwijang.test",
    "member2": "qa.member2@ttwijang.test",
    "free": "qa.free@ttwijang.test",
    "leave": "qa.leave@ttwijang.test",
}

# 시드가 만든 고정 uid
IDS = {
    "teamA": "qa000000-0000-0000-0000-00000000t0a1",
    "teamB": "qa000000-0000-0000-0000-00000000t0b1",
    "matchYesterday": "qa000000-0000-0000-0000-00000000f001",
    "league": "qa000000-0000-0000-0000-00000000l001",
    "leagueRecruit": "qa000000-0000-0000-0000-00000000l002",
    "lmYesterday": "qa000000-0000-0000-0000-0000000lm001",
    "lmNextWeek": "qa000000-0000-0000-0000-0000000lm002",
}

DEVICES = {
    "small": {"viewport": {"width": 360, "height": 740}, "device_scale_factor": 2, "is_mobile": True, "has_touch": True,
              "user_agent": "Mozilla/5.0 (Linux; Android 13; SM-A135N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"},
    "iphone": {"viewport": {"width": 390, "height": 844}, "device_scale_factor": 3, "is_mobile": True, "has_touch": True,
               "user_agent": "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"},
    "pc": {"viewport": {"width": 1440, "height": 900}},
}


class Report:
    def __init__(self, name):
        self.name = name
        self.rows = []
        self.dir = os.path.join(OUT, name)
        os.makedirs(self.dir, exist_ok=True)
        self.n = 0

    def add(self, step, ok, detail="", shot=None):
        self.rows.append({"step": step, "ok": ok, "detail": detail, "shot": shot})
        print(("✅" if ok else "❌"), step, ("— " + detail) if detail else "", flush=True)

    def write(self):
        ok = sum(1 for r in self.rows if r["ok"])
        lines = [f"# {self.name}", "", f"통과 {ok} / {len(self.rows)}", "", "| # | 단계 | 결과 | 내용 | 캡처 |", "|---|---|---|---|---|"]
        for i, r in enumerate(self.rows, 1):
            shot = os.path.basename(r["shot"]) if r["shot"] else ""
            d = r["detail"].replace("|", "\\|").replace("\n", " ")[:300]
            lines.append(f"| {i} | {r['step']} | {'✅' if r['ok'] else '❌'} | {d} | {shot} |")
        path = os.path.join(self.dir, "report.md")
        open(path, "w").write("\n".join(lines) + "\n")
        json.dump(self.rows, open(os.path.join(self.dir, "report.json"), "w"), ensure_ascii=False, indent=1)
        return path


CACHE_DIR = os.environ.get("QA_CACHE", os.path.join(OUT, "_static_cache"))


def _cached_static(route):
    import hashlib
    req = route.request
    if req.method != "GET":
        return route.continue_()
    key = hashlib.sha1(req.url.encode()).hexdigest()
    body_p, meta_p = os.path.join(CACHE_DIR, key), os.path.join(CACHE_DIR, key + ".json")
    if os.path.exists(body_p) and os.path.exists(meta_p):
        meta = json.load(open(meta_p))
        return route.fulfill(status=meta["status"], headers=meta["headers"], body=open(body_p, "rb").read())
    try:
        resp = route.fetch(timeout=180000)
    except Exception:
        return route.abort()
    body = resp.body()
    headers = {k: v for k, v in resp.headers.items() if k.lower() not in ("content-encoding", "content-length", "transfer-encoding")}
    if resp.status == 200:
        os.makedirs(CACHE_DIR, exist_ok=True)
        open(body_p, "wb").write(body)
        json.dump({"status": resp.status, "headers": headers}, open(meta_p, "w"))
    route.fulfill(status=resp.status, headers=headers, body=body)


class Session:
    """계정 하나 = 브라우저 컨텍스트 하나(쿠키·localStorage 분리)"""

    def __init__(self, browser, report: Report, who: str, device="small"):
        self.report = report
        self.who = who
        self.ctx: BrowserContext = browser.new_context(locale="ko-KR", timezone_id="Asia/Seoul", **DEVICES[device])
        self.ctx.add_init_script(f"try{{localStorage.setItem('selectedRegion','{REGION}')}}catch(e){{}}")
        # 카카오 SDK가 <head>에서 동기 로딩 — CDN이 느리면 화면 전체가 멈춰서 테스트에선 막는다(소셜 로그인은 자동화 대상 아님)
        self.ctx.route(re.compile(r"kakao(cdn)?\.(com|net)|tosspayments\.com|static\.nid\.naver\.com"), lambda route: route.abort())
        # 정적 파일(js/css/폰트/이미지)은 한 번 받아 디스크에 두고 계정마다 재사용 — 느린 회선에서 매번 1.3MB씩 받느라 멈췄다
        self.ctx.route(re.compile(r"^https://ttwijang\.kr/(adm/)?(js|css|fonts|img|static)/|\.(woff2?|ttf|otf)(\?|$)|fonts\.(googleapis|gstatic)\.com"), _cached_static)
        self.page: Page = self.ctx.new_page()
        self.page.set_default_timeout(45000)
        self.page.set_default_navigation_timeout(120000)
        self.console_errors = []
        self.api_errors = []
        self.page.on("console", lambda m: m.type == "error" and self.console_errors.append(m.text[:300]))
        self.page.on("pageerror", lambda e: self.console_errors.append("PAGEERROR " + str(e)[:300]))

        def on_resp(r):
            if "/api/" in r.url and r.status >= 400:
                body = ""
                try:
                    body = r.text()[:200]
                except Exception:
                    pass
                self.api_errors.append(f"{r.status} {r.request.method} {r.url.split('/api/')[-1][:80]} {body}")
        self.page.on("response", on_resp)

    # ---------- 기본 동작 ----------
    def shot(self, label, full=True):
        self.report.n += 1
        safe = re.sub(r"[^\w가-힣-]+", "_", label)[:60]
        path = os.path.join(self.report.dir, f"{self.report.n:03d}_{self.who}_{safe}.png")
        try:
            self.page.screenshot(path=path, full_page=full, timeout=20000)
        except Exception:
            try:
                self.page.screenshot(path=path, timeout=20000)
            except Exception:
                return None
        return path

    def goto(self, path, wait=1.2):
        url = path if path.startswith("http") else BASE + path
        self.page.goto(url, wait_until="domcontentloaded")
        try:
            self.page.wait_for_load_state("networkidle", timeout=8000)
        except Exception:
            pass
        time.sleep(wait)

    def login(self):
        self.goto("/email-login", wait=0.5)
        self.page.fill("#email", ACCOUNTS[self.who])
        self.page.fill("#password", PW)
        self.page.click("button.login-button")
        try:
            self.page.wait_for_url(lambda u: "/email-login" not in u, timeout=40000)
        except Exception:
            pass
        self.page.wait_for_timeout(1500)
        ok = "/email-login" not in self.page.url
        self.report.add(f"[{self.who}] 이메일 로그인", ok, self.page.url if not ok else "", None if ok else self.shot("login_fail"))
        return ok

    def take_errors(self):
        c, a = self.console_errors[:], self.api_errors[:]
        self.console_errors.clear()
        self.api_errors.clear()
        return c, a

    def toast(self, timeout=6000):
        """Element 토스트 문구를 읽는다 (확인창 문구와 섞이지 않게 토스트만)"""
        try:
            el = self.page.wait_for_selector(".el-message .el-message__content", timeout=timeout)
            return el.inner_text().strip()
        except Exception:
            try:  # 토스트 대신 알림창(alert)으로 안내하는 화면
                return self.page.inner_text(".el-message-box__message", timeout=500).strip()
            except Exception:
                return ""

    def confirm_box(self, accept=True, timeout=20000):
        try:
            self.page.wait_for_selector(".el-message-box", timeout=timeout)
        except Exception:
            return False
        btn = ".el-message-box__btns .el-button--primary" if accept else ".el-message-box__btns .el-button:not(.el-button--primary)"
        self.page.click(btn)
        self.page.wait_for_timeout(1200)
        return True

    # ---------- 화면 점검 ----------
    def layout_check(self):
        """가로 넘침, 스크롤 가능 여부(내용이 잘리는지)"""
        return self.page.evaluate("""() => {
          const vw = window.innerWidth;
          const issues = [];
          const doc = document.documentElement;
          if (doc.scrollWidth > vw + 2) issues.push('페이지 가로 넘침 ' + doc.scrollWidth + 'px > ' + vw + 'px');
          // 넘치는 요소 상위 몇 개
          const wide = [];
          for (const el of document.querySelectorAll('body *')) {
            const r = el.getBoundingClientRect();
            if (r.width > 0 && r.right > vw + 2 && getComputedStyle(el).position !== 'fixed') {
              let p = el.parentElement, clipped = false;
              while (p) { const s = getComputedStyle(p); if (/(hidden|auto|scroll|clip)/.test(s.overflowX)) { if (p.getBoundingClientRect().right <= vw + 2) { clipped = true; break; } } p = p.parentElement; }
              if (!clipped) wide.push((el.className && el.className.toString ? el.className.toString().slice(0,40) : el.tagName) + ' ' + Math.round(r.right) + 'px');
            }
            if (wide.length >= 3) break;
          }
          if (wide.length) issues.push('화면 밖 요소: ' + wide.join(', '));
          // 내용이 잘리는데 스크롤 안 되는 컨테이너
          const blocked = [];
          for (const el of document.querySelectorAll('.auth-layout, .auth-layout > *, .main, .futsal-layout, .main-layout')) {
            const s = getComputedStyle(el);
            if (el.scrollHeight > el.clientHeight + 4 && s.overflowY === 'hidden') {
              // 자식 중 스크롤 가능한 게 있으면 OK
              const scrollChild = Array.from(el.querySelectorAll('*')).some(c => { const cs = getComputedStyle(c); return /(auto|scroll)/.test(cs.overflowY) && c.scrollHeight > c.clientHeight + 4; });
              if (!scrollChild) blocked.push((el.className || el.tagName).toString().slice(0, 40) + ' ' + el.scrollHeight + '>' + el.clientHeight);
            }
          }
          if (blocked.length) issues.push('잘렸는데 스크롤 불가: ' + blocked.join(', '));
          return issues;
        }""")

    def scroll_to_bottom(self):
        """실제 사용자처럼 손가락으로 끝까지 내리고, 마지막 요소가 화면에 들어오는지"""
        return self.page.evaluate("""async () => {
          const cands = [document.scrollingElement, ...document.querySelectorAll('*')].filter(el => {
            if (!el) return false; const s = getComputedStyle(el);
            return el.scrollHeight > el.clientHeight + 4 && (el === document.scrollingElement || /(auto|scroll)/.test(s.overflowY));
          });
          for (const el of cands) { el.scrollTop = el.scrollHeight; }
          await new Promise(r => setTimeout(r, 400));
          return cands.length;
        }""")

    def visit(self, label, path, expect_text=None, ignore_api=()):
        """화면 하나를 열어 오류·레이아웃·스크롤을 점검"""
        self.take_errors()
        self.goto(path)
        problems = []
        body = self.page.inner_text("body")[:5000]
        if expect_text and expect_text not in body:
            problems.append(f"'{expect_text}' 문구 없음")
        if len(body.strip()) < 15:
            problems.append("빈 화면")
        problems += self.layout_check()
        self.scroll_to_bottom()
        c, a = self.take_errors()
        a = [x for x in a if not any(ig in x for ig in ignore_api)]
        if a:
            problems.append("API 오류: " + " / ".join(a[:3]))
        c = [x for x in c if "favicon" not in x and "net::ERR" not in x]
        if c:
            problems.append("콘솔 오류: " + " / ".join(c[:2]))
        path_shot = self.shot(label)
        self.report.add(f"[{self.who}] {label}", not problems, "; ".join(problems), path_shot)
        return not problems

    def close(self):
        self.ctx.close()


@contextmanager
def run(name, headless=True):
    report = Report(name)
    with sync_playwright() as p:
        browser = p.chromium.launch(headless=headless)
        try:
            yield browser, report
        finally:
            path = report.write()
            print("REPORT", path)
            browser.close()
