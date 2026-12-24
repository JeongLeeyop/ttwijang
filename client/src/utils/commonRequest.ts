import axios from 'axios';
import { getRefreshToken } from '@/utils/cookies';
import { performTokenRefresh } from '@/utils/tokenRefresh';

/* eslint-disable */
const service = axios.create({
  baseURL: process.env.VUE_APP_COMMON_API, // url = base url + request url
  timeout: 20000,
  // withCredentials: true // send cookies when cross-domain requests
});

// 로그인 토큰 첨부 — 파일 업로드는 로그인 필수(2026-12-04). 예전엔 이 헬퍼만 토큰을 안 붙였다.
service.interceptors.request.use((config: any) => {
  const token = window.localStorage.getItem('jwttoken');
  if (token) {
    config.headers = config.headers || {};
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// Response interceptors
service.interceptors.response.use(
  (response: any) => {
    const res = response.data;
    if (response.status !== 200) {
      return Promise.reject(new Error(res.message || 'Error'));
    }
    return response;
  },
  async (error: any) => {
    const { config, response } = error;
    // 예상치 못한 서버 오류(500대)는 내부 예외 문구(영문 스택 메시지 등)가 담길 수 있어 화면엔 안내 문구만 보인다(2026-12-04).
    // 사용자에게 보여줄 오류는 서버가 400/409로 보낸다(GlobalExceptionHandler).
    if (response && response.status >= 500 && response.data && typeof response.data === 'object') {
      response.data.message = '일시적인 오류가 발생했습니다. 잠시 후 다시 시도해주세요.';
    }
    // 토큰 만료(401)면 한 번만 갱신 후 재시도 — 업로드가 로그인 필수가 되어 만료 토큰이면 실패하므로
    if (response && response.status === 401 && config && !config._retry && getRefreshToken()) {
      config._retry = true;
      try {
        const newAccessToken = await performTokenRefresh();
        config.headers = config.headers || {};
        config.headers.Authorization = `Bearer ${newAccessToken}`;
        return await service(config);
      } catch (refreshError) {
        return Promise.reject(error);
      }
    }
    return Promise.reject(error);
  },
);

export default service;

