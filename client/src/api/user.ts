import qs from 'qs';
import axios from 'axios';
import request from '@/utils/request';
import { compressImage } from '@/utils/compressImage';

const PATH = '/client/user';

export const tokenCheck = (jwt: any) => {
  const token = {
    token: jwt,
  };
  return axios({
    method: 'post',
    url: '/oauth/check_token',
    data: qs.stringify(token),
  });
};

export const getUserInfo = () => request({
  url: `${PATH}/info`,
  method: 'get',
});

/**
 * FCM 푸시 토큰 등록/갱신 (안드로이드/iOS 앱 전용)
 */
export const saveFcmToken = (token: string) => request({
  url: `${PATH}/fcm-token`,
  method: 'post',
  data: { token },
});

/**
 * FCM 푸시 토큰 삭제 (로그아웃 시)
 */
export const deleteFcmToken = (token: string, accessToken?: string | null) => request({
  url: `${PATH}/fcm-token`,
  method: 'delete',
  params: { token },
  // 로그아웃은 이 요청 직후 저장된 로그인 토큰을 지운다. 인터셉터는 요청이 실제로 나갈 때 토큰을 읽어서
  // 그때는 이미 비어 있었다 → 서버가 사용자를 몰라 404, 기기 토큰이 남아 로그아웃한 폰에 푸시가 계속 갔다(2026-12-24).
  // 호출 시점의 토큰을 직접 실어 보낸다.
  ...(accessToken ? { headers: { Authorization: `Bearer ${accessToken}` } } : {}),
});

/**
 * 회원가입
 */
export interface RegisterData {
  email: string
  password: string
  actualName: string
  birth: string // YYYY-MM-DD format
  gender: number // 0: 남성, 1: 여성
  concatNumber: string
  marketingStatus: boolean
}

export const register = (data: RegisterData) => request({
  url: `${PATH}/join`,
  method: 'post',
  data,
});

export interface SocialProfileData {
  actualName: string
  birth: string
  gender: number
  concatNumber: string
  marketingStatus: boolean
}

export const completeSocialProfile = (data: SocialProfileData) => request({
  url: `${PATH}/complete-social-profile`,
  method: 'post',
  data,
});

/**
 * 휴대폰 인증 요청
 */
export const sendPhoneVerification = (phoneNumber: string) => request({
  url: `${PATH}/phone/verification`,
  method: 'post',
  data: { phoneNumber },
});

/**
 * 휴대폰 인증번호 확인
 */
export const verifyPhoneCode = (phoneNumber: string, code: string) => request({
  url: `${PATH}/phone/verify`,
  method: 'post',
  data: { phoneNumber, code },
});

/**
 * 휴대폰 번호 중복 확인
 */
export const checkPhoneNumberDuplicate = (phoneNumber: string) => request({
  url: `${PATH}/phone-check/${phoneNumber}`,
  method: 'get',
});

/**
 * 아이디(이메일) 찾기 - 휴대폰 인증 후 이메일 조회
 */
export const findEmail = (phoneNumber: string, verificationCode: string) => request({
  url: `${PATH}/find-email`,
  method: 'post',
  data: { phoneNumber, verificationCode },
});

/**
 * 비밀번호 재설정 요청 (이메일 + 휴대폰 인증)
 */
export const requestPasswordReset = (email: string, phoneNumber: string, verificationCode: string) => request({
  url: `${PATH}/password/reset-request`,
  method: 'post',
  data: { email, phoneNumber, verificationCode },
});

/**
 * 비밀번호 재설정
 */
export const resetPassword = (resetToken: string, newPassword: string) => request({
  url: `${PATH}/password/reset`,
  method: 'post',
  data: { resetToken, newPassword },
});

export const join = (data: any) => request({
  url: `${PATH}/join`,
  method: 'post',
  data,
});

export const updateUserInfo = (data: any) => request({
  url: `${PATH}/info`,
  method: 'put',
  data,
});

export const uploadProfileImage = async (file: File) => {
  const formData = new FormData();
  formData.append('file', await compressImage(file));
  formData.append('moduleName', 'profile');
  return request({
    url: '/attached-file/upload',
    method: 'post',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' },
  });
};

export const updateShop = (idx: any) => request({
  url: `${PATH}/setShop/${idx}`,
  method: 'put',
});

export const updateStation = (idx: any) => request({
  url: `${PATH}/setStation/${idx}`,
  method: 'put',
});

export const withdrawUser = (data: any) => request({
  url: `${PATH}/withdraw`,
  method: 'delete',
  data,
});

/* eslint-disable */
export const defaultJoinForm = () => {
  return {
    step: 1,
    actualName: '',
    birth: '',
    gender: null,
    concatNumber: '',
    email: '',
    postCode: '',
    address: '',
    addressDetail: '',
    dietExperience: '',
    height: '',
    weight: '',
    goalWeight: '',
    goalDate: '',
    activityLevel: '',
    dietPurpose: '',
    dietPrecaution: '',
    terms1: false,
    terms2: false,
    terms3: false,
    terms4: false,
    marketingStatus: false,
  };
};
