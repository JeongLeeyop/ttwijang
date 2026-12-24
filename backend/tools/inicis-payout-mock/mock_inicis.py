"""
KG이니시스 지급대행(AML) 모의 서버 — 로컬 정산 시나리오 테스트용. 실제 돈은 움직이지 않는다.

    python3 mock_inicis.py            # 127.0.0.1:9099, 이 폴더의 state.json / requests.log 사용

응답은 state.json으로 바꾼다(파일만 고치면 서버 재시작 없이 다음 요청부터 반영):
    {}                                                      모든 API 성공 (SA01 / SB01 / SC01 / SD01 / SM01)
    {"payreq": {"code": "EM13", "msg": "익일 지급 오류"}}    지급 요청 거절
    {"payreq": "drop"}                                      응답 없이 연결 끊기 (= 응답 불명 상황)
    {"payreq_del": {"code": "SB03", "msg": "삭제 성공"}}     지급 취소/미접수 처리 시 DEL 응답
    {"rows": [ {...송금결과 행...} ]}                         송금결과 조회(payresult) 데이터
받은 요청(헤더·본문)은 requests.log에 한 줄씩 남는다 — 전문 확인용.
"""
import json
import os
import sys
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import parse_qs, urlparse

HERE = os.path.dirname(os.path.abspath(__file__))
PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 9099
STATE = os.path.join(HERE, 'state.json')
LOG = os.path.join(HERE, 'requests.log')

DEFAULTS = {
    'upsert': {'code': 'SA01', 'msg': '서브몰 정보 등록 성공 하였습니다.'},
    'payreq': {'code': 'SB01', 'msg': '지급요청 데이터 등록 성공 하였습니다.'},
    'paycheck': {'code': 'SD01', 'msg': '잔액대사 내역 성공 하였습니다.', 'data': {'totalAmt': '1000000'}},
    'amlstatus': {'code': 'SM01', 'msg': 'AML 상태조회 성공 하였습니다.', 'data': {'amlExmnYn': 'Y', 'amlAuthExpiredYn': 'Y'}},
}


def load_state():
    try:
        with open(STATE, encoding='utf-8') as f:
            return json.load(f)
    except Exception:
        return {}


class Handler(BaseHTTPRequestHandler):
    def handle_any(self):
        length = int(self.headers.get('Content-Length') or 0)
        body = self.rfile.read(length).decode('utf-8') if length else ''
        url = urlparse(self.path)
        api = url.path.rsplit('/', 1)[-1]
        with open(LOG, 'a', encoding='utf-8') as f:
            f.write(json.dumps({
                'method': self.command, 'api': api, 'query': parse_qs(url.query),
                'xApiKey': self.headers.get('X-API-KEY'), 'xRequestId': self.headers.get('X-Request-ID'),
                'body': body,
            }, ensure_ascii=False) + '\n')

        state = load_state()
        is_delete = api == 'payreq' and '"DEL"' in body
        mode = state.get('payreq_del') if is_delete and 'payreq_del' in state else state.get(api)
        if mode == 'drop':
            self.close_connection = True
            self.connection.close()
            return
        if isinstance(mode, dict):
            resp = mode
        elif api == 'payresult':
            rows = state.get('rows', [])
            resp = {'code': 'SC01' if rows else 'SC02', 'msg': '송금결과 내역 조회', 'data': rows}
        elif is_delete:
            resp = {'code': 'SB03', 'msg': '지급요청 데이터 삭제 성공 하였습니다.'}
        else:
            resp = DEFAULTS.get(api, {'code': 'EB01', 'msg': '알 수 없는 API: ' + api})
        print(f'{self.command} {api} → {resp.get("code")}', flush=True)

        out = json.dumps(resp, ensure_ascii=False).encode('utf-8')
        self.send_response(200)
        self.send_header('Content-Type', 'application/json;charset=utf-8')
        self.send_header('Content-Length', str(len(out)))
        self.end_headers()
        self.wfile.write(out)

    do_GET = do_POST = handle_any

    def log_message(self, *args):
        pass


if __name__ == '__main__':
    print(f'이니시스 지급대행 모의 서버 — http://127.0.0.1:{PORT}/rest/api/openmall', flush=True)
    HTTPServer(('127.0.0.1', PORT), Handler).serve_forever()
