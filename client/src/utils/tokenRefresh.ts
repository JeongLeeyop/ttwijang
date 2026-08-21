import { refreshAccessToken } from '@/api/oauth';
import {
  getRefreshToken, setToken, setRefreshToken,
} from '@/utils/cookies';

// utils/request.ts(axios 인터셉터)와 store/modules/user.ts 양쪽에서 재사용된다.
// 두 모듈이 서로를 import하지 않도록 이 파일을 별도로 둔다(순환 참조 방지).
let refreshPromise: Promise<string> | null = null;

/**
 * refresh token으로 access token을 재발급하고, 쿠키/localStorage를 갱신한다.
 * 동시에 여러 요청이 401을 받아도 실제 재발급 호출은 한 번만 나가도록 in-flight promise를 공유한다.
 */
export const performTokenRefresh = (): Promise<string> => {
  if (refreshPromise) {
    return refreshPromise;
  }

  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    return Promise.reject(new Error('저장된 refresh token이 없습니다.'));
  }

  refreshPromise = refreshAccessToken(refreshToken)
    .then((response) => {
      const accessToken = response.data.access_token;
      const newRefreshToken = response.data.refresh_token || refreshToken;

      setToken(accessToken);
      setRefreshToken(newRefreshToken);
      window.localStorage.setItem('jwttoken', accessToken);

      return accessToken;
    })
    .finally(() => {
      refreshPromise = null;
    });

  return refreshPromise;
};
