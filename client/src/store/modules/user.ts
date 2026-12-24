import {
  VuexModule,
  Module,
  Action,
  Mutation,
  getModule,
} from 'vuex-module-decorators';
import {
  getToken, getTokenDecode, setToken, removeToken,
  setRefreshToken, removeRefreshToken,
} from '@/utils/cookies';
import {
  getNaverLogin,
  getNaverMe,
  getKakaoLogin,
  getAccessToken,
  getAppleLogin,
  getNaverAccess,
  emailLogin,
} from '@/api/oauth';
import { getUserInfo } from '@/api/user';
import { performTokenRefresh } from '@/utils/tokenRefresh';
import { resendFcmTokenIfPending, clearFcmTokenOnLogout } from '@/utils/nativeBridge';
import store from '@/store';
import router from '@/router';
import { storageKey } from '@/enums/localStorage';

export interface IUserState {
  token: string
  userId: string
  roles: string[]
  errorMessage: string
}

export interface EmailLoginPayload {
  email: string
  password: string
}

@Module({ dynamic: true, store, name: 'user' })
class User extends VuexModule implements IUserState {
  public isLogin = false;

  public token = getToken() || ''

  public userId = ''

  public infoEmail = ''

  public infoName = ''

  public infoTel = ''

  public roles: string[] = []

  public errorMessage = ''

  public joinStatus = true

  @Mutation
  private SET_TOKEN(token: string) {
    this.token = token;
    if ((window as any).jwtSave != null) {
      // (window as any).jwtSave.postMessage(token);
    }
  }

  @Mutation
  private SET_EMAIL(email: string) {
    this.infoEmail = email;
  }

  @Mutation
  private SET_TEL(tel: string) {
    this.infoTel = tel;
  }

  @Mutation
  private SET_NAME(name: string) {
    this.infoName = name;
  }

  @Mutation
  private SET_USER_ID(userId: string) {
    this.userId = userId;
  }

  @Mutation
  private SET_IS_LOGIN(status: boolean) {
    this.isLogin = status;
  }

  @Mutation
  private SET_ROLES(roles: string[]) {
    this.roles = roles;
  }

  @Mutation
  private SET_ERROR_MESSAGE(errorMessage: string) {
    this.errorMessage = errorMessage;
  }

  @Mutation
  private SET_JOIN_STATUS(status: boolean) {
    this.joinStatus = status;
  }

  /**
   * 이메일/비밀번호 로그인
   */
  @Action
  public async EmailLogin(payload: EmailLoginPayload): Promise<void> {
    try {
      const response = await emailLogin(payload.email, payload.password);
      const accessToken = response.data.access_token;

      setToken(accessToken);
      this.SET_TOKEN(accessToken);
      window.localStorage.setItem('jwttoken', accessToken);
      if (response.data.refresh_token) {
        setRefreshToken(response.data.refresh_token);
      }
      await this.GetUserInfo();
    } catch (error: any) {
      const errorMsg = error.response?.data?.error_description || '로그인에 실패했습니다.';
      this.SET_ERROR_MESSAGE(errorMsg);
      throw new Error(errorMsg);
    }
  }

  @Action
  public async KakaoLogin(code: string): Promise<void> {
    try {
      const tokenRes = await getAccessToken(code);
      const jwtRes = await getKakaoLogin(tokenRes.data.access_token);
      const accessToken = jwtRes.data.access_token;
      setToken(accessToken);
      this.SET_TOKEN(accessToken);
      window.localStorage.setItem('jwttoken', accessToken);
      if (jwtRes.data.refresh_token) {
        setRefreshToken(jwtRes.data.refresh_token);
      }
      await this.GetUserInfo();
    } catch (error: any) {
      const errorMsg = error.response?.data?.error_description || '카카오 로그인에 실패했습니다.';
      this.SET_ERROR_MESSAGE(errorMsg);
      throw error;
    }
  }

  @Action
  public async NaverLogin(code: string) {
    return new Promise((resolve, reject) => {
      const redirectUri = `${window.location.origin}/login`;
      getNaverLogin(code, redirectUri).then((jwt) => {
        this.SET_TOKEN(jwt.data.body.access_token);
        resolve('');
      }).catch(reject);
    });
  }

  @Action
  public async NaverAccess(): Promise<void> {
    const jwt = await getNaverAccess(this.token);
    const accessToken = jwt.data.body.access_token;
    setToken(accessToken);
    this.SET_TOKEN(accessToken);
    window.localStorage.setItem('jwttoken', accessToken);
    if (jwt.data.body.refresh_token) {
      setRefreshToken(jwt.data.body.refresh_token);
    }
    await this.GetUserInfo();
  }

  @Action
  public async NaverMe(): Promise<void> {
    try {
      const res = await getNaverMe(this.token);
      this.SET_NAME(res.data.body.response.name);
      // 네이버는 하이픈이 섞인 형태("010-1234-5678")로 내려주므로 폼 입력 형식(숫자만)에 맞춘다
      this.SET_TEL((res.data.body.response.mobile || '').replace(/[^0-9]/g, ''));
      this.SET_EMAIL(res.data.body.response.email);
    } catch (e) {
      // 프로필 정보 조회 실패는 로그인 흐름에 영향 없음
    }
  }

  @Action
  public async AppleLogin(params: any) {
    return new Promise((resolve, reject) => {
      getAppleLogin(params).then((jwt) => {
        if (!jwt.data.body || !jwt.data.body.access_token) {
          reject(new Error('Apple 로그인 실패'));
          return;
        }
        setToken(jwt.data.body.access_token);
        this.SET_TOKEN(jwt.data.body.access_token);
        window.localStorage.setItem('jwttoken', jwt.data.body.access_token);
        if (jwt.data.body.refresh_token) {
          setRefreshToken(jwt.data.body.refresh_token);
        }
        this.GetUserInfo();
        resolve('');
      }).catch(reject);
    });
  }

  /**
   * 이미 저장되어 있는 access token으로 세션을 복원한다 (자동로그인 부팅 경로).
   * LogOut()과 달리 저장소를 건드리지 않고 그대로 재사용한다.
   */
  @Action
  public async LoadJwt(jwttoken: any) {
    window.localStorage.setItem('jwttoken', jwttoken);
    setToken(jwttoken);
    this.SET_TOKEN(jwttoken);
    await this.GetUserInfo();
  }

  /**
   * 자동로그인: refresh token으로 access token을 재발급하여 세션을 복원한다.
   */
  @Action
  public async RefreshAccessToken(): Promise<void> {
    const accessToken = await performTokenRefresh();
    this.SET_TOKEN(accessToken);
    await this.GetUserInfo();
  }

  @Action
  public async GetUserInfo() {
    if (this.token) {
      const data: any = getTokenDecode();
      this.SET_ROLES(data.authorities);
      this.SET_USER_ID(data.user_name);
      this.SET_IS_LOGIN(true);
      try {
        const res = await getUserInfo();
        this.SET_JOIN_STATUS(res.data.joinStatus ?? true);
      } catch (e) {
        // API 실패 시 기존 로그인 상태 유지
      }
      resendFcmTokenIfPending();
    }
  }

  @Action
  public SetJoinStatus(status: boolean) {
    this.SET_JOIN_STATUS(status);
  }

  @Action
  public async LogOut() {
    clearFcmTokenOnLogout();
    removeToken();
    removeRefreshToken();
    window.localStorage.removeItem('jwttoken');
    window.localStorage.removeItem('isRegister');
    window.localStorage.removeItem(storageKey.pickUpPlace);
    window.localStorage.removeItem(storageKey.stationPlace);
    // Reset visited views and cached views
    this.SET_IS_LOGIN(false);
    this.SET_TOKEN('');
    this.SET_ROLES([]);
    this.SET_USER_ID('');
    this.SET_JOIN_STATUS(true);
  }

  @Action
  public ResetErrorMessage() {
    this.SET_ERROR_MESSAGE('');
  }
}

export const UserModule = getModule(User);
