import cookies from 'js-cookie';
import jwtDecode from 'jwt-decode';
import moment from 'moment';

// User
const tokenKey = 'access_token';
const refreshTokenKey = 'refreshToken';

export const getTokenDecode = () => jwtDecode(cookies.get(tokenKey) || '');
export const getToken = () => cookies.get(tokenKey);
// 자동로그인: 세션 쿠키(만료일 미지정)는 앱/브라우저 재시작 시 유실될 수 있어
// refresh token 유효기간(30일)과 맞춰 명시적으로 지정한다.
export const setToken = (token: any) => cookies.set(tokenKey, token, { expires: 30 });
export const removeToken = () => cookies.remove(tokenKey);

// refresh token은 만료 개념이 없는 localStorage에 보관 (jwttoken과 동일한 패턴)
export const getRefreshToken = () => window.localStorage.getItem(refreshTokenKey) || '';
export const setRefreshToken = (token: string) => window.localStorage.setItem(refreshTokenKey, token);
export const removeRefreshToken = () => window.localStorage.removeItem(refreshTokenKey);
export const setRedirectUrl = (redirectUrl: any) => cookies.set('redirectUrl', redirectUrl);
export const getRedirectUrl = () => cookies.get('redirectUrl');
export const removeRedirectUrl = () => cookies.remove('redirectUrl');

const visitKey = `visitHistory${moment().format('YYYYMMDD')}`;
export const getVisitKey = () => cookies.get(visitKey);
export const setVisitKey = () => cookies.set(visitKey, '1', { expires: 1 });

export const getTokenInfo: any = () => {
  const token = getTokenDecode();
  return token;
};

export const getJwtInfo = (key: any) => {
  return getTokenInfo()[key];
};
