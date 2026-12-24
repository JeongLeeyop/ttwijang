import request from '@/utils/request';
import { compressImage } from '@/utils/compressImage';

// 팀 목록 조회
export function getTeamList(params?: {
  regionCode?: string
  region?: string
  regionSido?: string
  regionSigungu?: string
  activityDay?: string
  ageGroup?: string
  page?: number
  size?: number
}) {
  return request({
    url: '/team',
    method: 'get',
    params,
  });
}

// 내 팀 목록 조회
export function getMyTeams() {
  return request({
    url: '/team/my',
    method: 'get',
  });
}

// 팀 상세 조회
export function getTeamDetail(uid: string) {
  return request({
    url: `/team/${uid}`,
    method: 'get',
  });
}

// 팀 코드로 조회
export function getTeamByCode(teamCode: string) {
  return request({
    url: `/team/code/${teamCode}`,
    method: 'get',
  });
}

// 팀 생성
export interface CreateTeamRequest {
  name: string
  teamCode: string
  description?: string
  logoFileUid?: string
  establishedYear?: number
  activeDays?: number
  activeTimeSlots?: number
  regionSido?: string
  regionSigungu?: string
  homeStadium?: string
  homeStadiumAddress?: string
  ageGroups?: number
  genderType?: number
  skillLevel?: number
  bankName?: string
  bankAccount?: string
  refundBankName?: string
  refundBankAccount?: string
  joinFee?: number
  monthlyFee?: number
  featureTags?: string
  recruitingMembers?: boolean
  recruitmentDescription?: string
  teamPhotoFileUid?: string
}

export function createTeam(data: CreateTeamRequest) {
  return request({
    url: '/team',
    method: 'post',
    data,
  });
}

// 팀 정보 수정
export interface UpdateTeamRequest extends Partial<CreateTeamRequest> {
  uid: string
}

export function updateTeam(data: UpdateTeamRequest) {
  return request({
    url: `/team/${data.uid}`,
    method: 'put',
    data,
  });
}

// 팀 삭제
export function deleteTeam(uid: string) {
  return request({
    url: `/team/${uid}`,
    method: 'delete',
  });
}

// 팀 가입 신청
export interface JoinTeamRequest {
  teamUid: string
  position?: string
  message?: string
}

export function joinTeam(data: JoinTeamRequest) {
  return request({
    url: '/team/join',
    method: 'post',
    data,
  });
}

// 팀 가입 신청 처리
export interface ProcessJoinRequest {
  memberUid: string
  approved: boolean
}

export function processJoinRequest(data: ProcessJoinRequest) {
  return request({
    url: '/team/join/process',
    method: 'post',
    data,
  });
}

// 팀 가입 대기 목록 조회 (운영자용)
export function getPendingRequests(teamUid: string) {
  return request({
    url: `/team/${teamUid}/pending`,
    method: 'get',
  });
}

// 팀 멤버 목록 조회
export function getTeamMembers(teamUid: string) {
  return request({
    url: `/team/${teamUid}/members`,
    method: 'get',
  });
}

// 팀 탈퇴
export function leaveTeam(teamUid: string) {
  return request({
    url: `/team/${teamUid}/leave`,
    method: 'post',
  });
}

// 운영자 위임
export function delegateOwner(teamUid: string, newOwnerUid: string) {
  return request({
    url: `/team/${teamUid}/delegate/${newOwnerUid}`,
    method: 'post',
  });
}

// 팀 코드 중복 확인
export function checkTeamCode(teamCode: string) {
  return request({
    url: `/team/check-code/${teamCode}`,
    method: 'get',
  });
}

// 팀 검색
export function searchTeams(keyword: string) {
  return request({
    url: '/team/search',
    method: 'get',
    params: { keyword },
  });
}

// BR-01/BR-02: 팀 가입/생성 가능 여부 확인
export interface MembershipStatus {
  hasTeam: boolean
  hasPendingRequest: boolean
  hasCreatedTeam: boolean
  canJoinTeam: boolean
  canCreateTeam: boolean
}

export function checkMembershipStatus() {
  return request({
    url: '/team/membership-status',
    method: 'get',
  });
}

// 초대 코드로 팀 가입
export function joinTeamByCode(teamCode: string) {
  return request({
    url: `/team/join/code/${teamCode}`,
    method: 'post',
  });
}

// 초대 링크 코드로 팀 조회
export function getTeamByInviteCode(inviteCode: string) {
  return request({
    url: `/team/by-invite/${inviteCode}`,
    method: 'get',
  });
}

// 초대 링크 코드로 즉시 팀 가입
export function joinTeamByInviteCode(inviteCode: string) {
  return request({
    url: `/team/join/invite/${inviteCode}`,
    method: 'post',
  });
}

// 회원 모집 설정 저장
export interface RecruitmentRequest {
  featureTags?: string
  activeDays?: number
  activeTimeSlots?: number
  regionSido?: string
  regionSigungu?: string
  joinFee?: number
  monthlyFee?: number
  genderType?: number
  ageGroups?: number
  teamPhotoFileUid?: string
  recruitmentDescription?: string
}

export function saveRecruitment(teamUid: string, data: RecruitmentRequest) {
  return request({
    url: `/team/${teamUid}/recruitment`,
    method: 'post',
    data,
  });
}

// 회원 모집 중인 팀 목록 조회
export function getRecruitingTeams(params?: {
  regionCode?: string
  regionSido?: string
  regionSigungu?: string
  genderType?: number
  ageGroups?: number
  activeDays?: number
  activeTimeSlots?: number
  featureTag?: string
  page?: number
  size?: number
}) {
  return request({
    url: '/team/recruiting',
    method: 'get',
    params,
  });
}

// 회원 모집 종료
export function stopRecruitment(teamUid: string) {
  return request({
    url: `/team/${teamUid}/recruitment/stop`,
    method: 'post',
  });
}

// 팀 사진 업로드
export async function uploadTeamPhoto(file: File) {
  const formData = new FormData();
  formData.append('file', await compressImage(file));
  return request({
    url: '/team/upload',
    method: 'post',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' },
  });
}

// 내 가입 대기 정보 조회
export interface PendingInfo {
  memberUid: string
  teamUid: string
  teamName: string
  teamCode: string
  teamLogoUrl: string | null
  ownerName: string | null
  memberCount: number
  region: string
  position: string | null
  appliedDate: string
}

export function getMyPendingInfo() {
  return request({
    url: '/team/my/pending',
    method: 'get',
  });
}

// 내 팀 신청/소속 현황 (신청내역 '팀' 탭)
export interface MyApplicationStatus {
  status: 'NONE' | 'PENDING' | 'PAYMENT_PENDING' | 'APPROVED' | 'LEAVE_PENDING'
  memberUid: string | null
  teamUid: string | null
  teamName: string | null
  teamCode: string | null
  teamLogoUrl: string | null
  ownerName: string | null
  memberCount: number | null
  region: string | null
  position: string | null
  appliedDate: string | null
  joinFee: number | null
  monthlyFee: number | null
  joinFeeRequired: boolean | null
  monthlyFeeRequired: boolean | null
}

export function getMyApplicationStatus() {
  return request({
    url: '/team/my/application-status',
    method: 'get',
  });
}

// 팀 삭제 요청
export function checkTeamDeleteEligibility(teamUid: string) {
  return request({
    url: `/team/${teamUid}/delete-eligibility`,
    method: 'get',
  });
}

export function requestDeleteTeam(teamUid: string) {
  return request({
    url: `/team/${teamUid}/delete-request`,
    method: 'post',
  });
}

// 가입 신청 취소
export function cancelJoinRequest() {
  return request({
    url: '/team/my/pending',
    method: 'delete',
  });
}

// 팀 대시보드 조회
export interface TeamDashboard {
  matchTotal: number
  matchWins: number
  matchDraws: number
  matchLosses: number
  matchWinRate: number
  leaguePlayed: number
  leagueWins: number
  leagueDraws: number
  leagueLosses: number
  leagueWinRate: number
  leaguePoints: number
  leagueGoalsFor: number
  leagueGoalsAgainst: number
  leagueGoalDifference: number
  leagueRanking: number | null
  mannerScore: number
}

export function getTeamDashboard(teamUid: string) {
  return request({
    url: `/team/${teamUid}/dashboard`,
    method: 'get',
  });
}

// 팀 탈퇴 신청
export function requestLeaveTeam(teamUid: string) {
  return request({
    url: `/team/${teamUid}/leave-request`,
    method: 'post',
  });
}

// 탈퇴 신청 목록 조회 (운영자용)
export function getPendingLeaveRequests(teamUid: string) {
  return request({
    url: `/team/${teamUid}/leave-pending`,
    method: 'get',
  });
}

// 탈퇴 신청 처리 (운영자용)
export function processLeaveRequest(data: { memberUid: string, approved: boolean }) {
  return request({
    url: '/team/leave-request/process',
    method: 'post',
    data,
  });
}

// 팀원 강제 탈퇴 (운영자) — 정기결제도 함께 해지됨
export function kickMember(teamUid: string, userUid: string) {
  return request({
    url: `/team/${teamUid}/members/${userUid}`,
    method: 'delete',
  });
}

// ─── 팀 지급 계좌 (이니시스 지급대행 서브몰, 대표자 = 운영자) ───
export type PayoutAccountStatus = 'NOT_REGISTERED' | 'REGISTERED' | 'FAILED'

export interface PayoutAccount {
  teamUid: string
  teamName: string
  /** false면 아직 등록한 적 없음 — 값은 운영자 정보로 미리 채운 기본값 */
  saved: boolean
  accountHolder?: string
  bankCode?: string
  accountNo?: string
  phone?: string
  email?: string
  birthDate?: string
  status?: PayoutAccountStatus
  resultMsg?: string
  registeredAt?: string
  teamRefundBankName?: string
  teamRefundBankAccount?: string
  /** 운영자 프로필 실명 — 예금주와 다르면 저장 전에 확인 창을 띄운다 */
  ownerName?: string
}

export interface PayoutAccountSaveRequest {
  accountHolder: string
  bankCode: string
  accountNo: string
  phone: string
  email: string
  birthDate: string
}

export function getTeamPayoutAccount(teamUid: string) {
  return request({ url: `/team/${teamUid}/payout-account`, method: 'get' });
}

// 이니시스 서브몰 등록까지 기다리므로 넉넉히
export function saveTeamPayoutAccount(teamUid: string, data: PayoutAccountSaveRequest) {
  return request({
    url: `/team/${teamUid}/payout-account`, method: 'put', data, timeout: 60000,
  });
}
