import axios from 'axios';
import { Message, MessageBox } from 'element-ui';
import { UserModule } from '@/store/modules/user';
import router from '@/router';
import { getToken } from '@/utils/cookies';

const service = axios.create({
  baseURL: process.env.VUE_APP_BASE_API, // url = base url + request url
  timeout: 5000,
  // withCredentials: true // send cookies when cross-domain requests
});

// Request interceptor — attach admin JWT token
service.interceptors.request.use((config) => {
  const token = getToken();
  if (token) {
    config.headers = config.headers || {};
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// Response interceptors
service.interceptors.response.use(
  (response) => {
    // Some example codes here:
    // code == 20000: success
    // code == 50001: invalid access token
    // code == 50002: already login in other place
    // code == 50003: access token expired
    // code == 50004: invalid user (user not exist)
    // code == 50005: username or password is incorrect
    // You can change this part for your own usage.
    const res = response.data;
    if (response.status !== 200) {
      Message({
        message: res.message || 'Error',
        type: 'error',
        duration: 5 * 1000,
      });
      return Promise.reject(new Error(res.message || 'Error'));
    }
    return response;
  },
  (error) => {
    const res = error.response;
    // 네트워크 오류·타임아웃은 response가 없다 — 예전엔 res.data 접근에서 TypeError가 나 원인이 가려졌다(2026-12-04).
    // 지급 요청처럼 응답을 못 받은 경우 "실패"가 아니라 "결과 불명"일 수 있으므로 그대로 알린다.
    if (!res) {
      const timeout = error.code === 'ECONNABORTED';
      const err: any = new Error(timeout
        ? '서버 응답 시간이 초과됐습니다. 처리됐는지 목록을 새로고침해 확인해주세요.'
        : '서버에 연결할 수 없습니다. 네트워크를 확인해주세요.');
      err.code = error.code; // 정산 지급 화면이 ECONNABORTED로 "처리 중일 수 있음" 안내를 띄운다
      err.response = { data: { message: err.message } };
      return Promise.reject(err);
    }
    if ((res.data && res.data.error === 'invalid_token') || res.status === 401) {
      UserModule.ResetToken();
      Message.warning('로그인이 만료되었습니다. 다시 로그인해주세요.');
      router.push('/login').catch(() => undefined);
      // 예전엔 return false로 "성공" 처리돼 화면이 저장 완료로 보이거나 false.data에서 오류가 났다 → 실패로 넘긴다
      const err: any = new Error('로그인이 만료되었습니다.');
      err.response = res;
      return Promise.reject(err);
    }
    // 화면에서 e.response.data.message(서버 오류 메시지)를 읽을 수 있게 response를 붙여서 넘긴다
    const err: any = new Error(res?.data?.message || res?.message || 'Error');
    err.response = res;
    return Promise.reject(err);
  },
);

export default service;
