<template>
  <div class="main mypage-page">
    <div class="mypage-wrapper content">
      <section class="profile-section">
        <div class="profile-header">
          <div class="profile-info">
            <h2 class="profile-name">{{ userProfile.name }}<span class="profile-name-suffix">님</span></h2>
          </div>
          <button class="profile-edit-btn" @click="editProfile">
            프로필 수정
          </button>
        </div>

        <!-- Stats Row Section -->
        <section class="stats-row-section">
          <div class="stat-button">
            <div class="stat-label">매너점수</div>
            <div class="stat-value">
              <i v-if="isLoadingStats" class="el-icon-loading"></i>
              <span v-else>{{ userStats.mannerscore }}</span>
            </div>
          </div>
          <div class="stat-button" :class="{ 'clickable': myTeamCode || isJoinPending }" @click="goToMyTeam">
            <div class="stat-label">
              <i v-if="isLoadingTeam" class="el-icon-loading"></i>
              <span v-else>{{ userStats.teamLabel }}</span>
            </div>
            <div class="stat-value">
              <i v-if="isLoadingTeam" class="el-icon-loading"></i>
              <span v-else>{{ userStats.team }}</span>
            </div>
          </div>
          <div class="stat-button">
            <div class="stat-label">참여 경기수</div>
            <div class="stat-value">
              <i v-if="isLoadingMatches" class="el-icon-loading"></i>
              <span v-else>{{ userStats.matches }}</span>
            </div>
          </div>
        </section>

        <!-- Cash/Wallet Section -->
        <section class="wallet-section">
        <div class="wallet-card">
          <div class="wallet-header">
            <span class="wallet-label">나의 캐쉬</span>
          </div>
          <div class="wallet-balance">
            <div class="balance-wrapper">
              <span class="balance-amount">{{ formatCurrency(userWallet.points) }}</span>
              <span class="balance-unit">원</span>
            </div>
            <button class="wallet-btn charge-btn" @click="chargePoints">
              캐쉬 충전
            </button>
          </div>
        </div>
        </section>

        <!-- Guide Section -->
        <section class="guide-section">
          <div class="guide-card">
            <div class="guide-header">
              <span class="guide-label">매너점수 시스템을 소개합니다.</span>
              <button class="guide-btn" @click="openGuideDetail">
                <i class="el-icon-s-unfold"></i>
                뛰장 가이드
              </button>
            </div>
          </div>
        </section>
      </section>

      <!-- Menu List Section -->
      <section class="menu-section">
        <div class="menu-list">
          <div class="menu-item" @click="$router.push({ name: 'About' })">
            <div class="menu-icon">
              <i class="el-icon-info"></i>
            </div>
            <span class="menu-text">뛰장 소개</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <div class="menu-item" @click="navigateTo('my-matches')">
            <div class="menu-icon">
              <i class="el-icon-document-copy"></i>
            </div>
            <span class="menu-text">신청 내역</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <!-- 팀 내역 — 미구현 (TODO)
          <div class="menu-item" @click="navigateTo('my-leagues')">
            <div class="menu-icon">
              <i class="el-icon-user-solid"></i>
            </div>
            <span class="menu-text">팀 내역</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          -->
          <div class="menu-item" @click="navigateToCashHistory">
            <div class="menu-icon">
              <i class="el-icon-s-management"></i>
            </div>
            <span class="menu-text">캐쉬 사용내역</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <!-- 구장 제휴 — 미구현 (TODO)
          <div class="menu-item" @click="navigateTo('my-coupons')">
            <div class="menu-icon">
              <i class="el-icon-location"></i>
            </div>
            <span class="menu-text">구장 제휴</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          -->
          <div class="menu-item" @click="navigateTo('sponsor-apply')">
            <div class="menu-icon">
              <i class="el-icon-thumb"></i>
            </div>
            <span class="menu-text">팀 광고 신청</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <div class="menu-item" @click="navigateTo('faq')">
            <div class="menu-icon">
              <i class="el-icon-question"></i>
            </div>
            <span class="menu-text">자주 묻는 질문</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <div class="menu-item" @click="navigateTo('notice')">
            <div class="menu-icon">
              <i class="el-icon-bell"></i>
            </div>
            <span class="menu-text">공지사항</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <div class="menu-item" @click="navigateTo('business-info')">
            <div class="menu-icon">
              <i class="el-icon-office-building"></i>
            </div>
            <span class="menu-text">사업자정보</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <div class="menu-item" @click="navigateTo('terms')">
            <div class="menu-icon">
              <i class="el-icon-document"></i>
            </div>
            <span class="menu-text">이용약관</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <div class="menu-item" @click="navigateTo('privacy')">
            <div class="menu-icon">
              <i class="el-icon-lock"></i>
            </div>
            <span class="menu-text">개인정보처리방침</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <div class="menu-item" @click="navigateTo('refund-policy')">
            <div class="menu-icon">
              <i class="el-icon-money"></i>
            </div>
            <span class="menu-text">환불정책</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <div class="menu-item" @click="navigateTo('service-info')">
            <div class="menu-icon">
              <i class="el-icon-time"></i>
            </div>
            <span class="menu-text">서비스 제공방법 및 제공기간</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <!-- 설정 — 미구현 (TODO)
          <div class="menu-item" @click="navigateTo('settings')">
            <div class="menu-icon">
              <i class="el-icon-setting"></i>
            </div>
            <span class="menu-text">설정</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          -->
          <!-- 도움말 — 미구현 (TODO)
          <div class="menu-item" @click="navigateTo('help')">
            <div class="menu-icon">
              <i class="el-icon-question"></i>
            </div>
            <span class="menu-text">도움말</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          -->
          <div v-if="showFeeMenuItem" class="menu-item" @click="navigateTo('team-fee-manage')">
            <div class="menu-icon">
              <i class="el-icon-bank-card"></i>
            </div>
            <span class="menu-text">정기결제 관리</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <div v-if="myTeamUid && !isTeamOwner && !isLeavePending" class="menu-item leave-team-item" @click="handleLeaveTeam">
            <div class="menu-icon">
              <i class="el-icon-remove-outline"></i>
            </div>
            <span class="menu-text">팀 탈퇴</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <div v-if="myTeamUid && !isTeamOwner && isLeavePending" class="menu-item leave-team-pending-item">
            <div class="menu-icon">
              <i class="el-icon-loading"></i>
            </div>
            <span class="menu-text">탈퇴 신청 대기 중</span>
          </div>
          <div class="menu-item" @click="openBlockedDialog">
            <div class="menu-icon">
              <i class="el-icon-circle-close"></i>
            </div>
            <span class="menu-text">차단한 사용자 관리</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <div class="menu-item logout-item" @click="logout">
            <div class="menu-icon">
              <i class="el-icon-switch-button"></i>
            </div>
            <span class="menu-text">로그아웃</span>
            <i class="el-icon-arrow-right"></i>
          </div>
          <!-- 남색 배경 위 링크로 두면 보이지 않아 메뉴 항목으로 둠 — App Store 심사 5.1.1(v): 탈퇴 메뉴는 찾기 쉬워야 함 -->
          <div class="menu-item withdraw-item" @click="openWithdrawDialog">
            <div class="menu-icon">
              <i class="el-icon-user"></i>
            </div>
            <span class="menu-text">회원 탈퇴</span>
            <i class="el-icon-arrow-right"></i>
          </div>
        </div>
      </section>

      <!-- Footer Spacing -->
      <div class="footer-spacing"></div>
    </div>

    <!-- 회원 탈퇴 — 백엔드는 익명화 방식(ClientUserService.withdraw), 안내 문구는 accountDelete.vue와 맞출 것 -->
    <el-dialog
      title="회원 탈퇴"
      :visible.sync="withdrawDialogVisible"
      width="90%"
      custom-class="withdraw-dialog"
      append-to-body
    >
      <div v-if="isTeamOwner" class="withdraw-blocked">
        팀 운영자는 탈퇴할 수 없습니다.<br>
        팀 설정에서 운영자를 다른 멤버에게 위임한 뒤 탈퇴해 주세요.
      </div>
      <template v-else>
        <ul class="withdraw-notice">
          <li>
            보유 캐시 <strong>{{ userWallet.points.toLocaleString() }}원</strong>은 탈퇴 즉시 소멸되며 환불되지 않습니다.
          </li>
          <li>이용 중인 팀 월 회비 정기결제는 자동으로 해지되고, 소속 팀에서도 탈퇴됩니다.</li>
          <li>이름·연락처 등 개인정보는 삭제되며, 결제 기록은 관계 법령에 따라 5년간 보관됩니다.</li>
          <li>탈퇴한 계정은 복구할 수 없습니다.</li>
        </ul>
        <el-input
          v-model="withdrawReason"
          type="textarea"
          :rows="3"
          maxlength="200"
          placeholder="탈퇴 사유를 알려주세요 (선택)"
        />
        <el-checkbox v-model="withdrawAgreed" class="withdraw-agree">
          위 내용을 확인했으며 탈퇴에 동의합니다.
        </el-checkbox>
      </template>
      <span slot="footer">
        <el-button @click="withdrawDialogVisible = false">취소</el-button>
        <el-button
          v-if="!isTeamOwner"
          type="danger"
          :disabled="!withdrawAgreed"
          :loading="isWithdrawing"
          @click="submitWithdraw"
        >
          탈퇴하기
        </el-button>
      </span>
    </el-dialog>

    <!-- 차단한 사용자 — 팀 페이지에서 차단한 사용자 목록·해제 (backend api/report) -->
    <el-dialog
      title="차단한 사용자"
      :visible.sync="blockedDialogVisible"
      width="90%"
      append-to-body
    >
      <div v-loading="isBlockedLoading">
        <p v-if="blockedUsers.length === 0" class="blocked-empty">차단한 사용자가 없습니다.</p>
        <div
          v-for="user in blockedUsers"
          :key="user.userUid"
          class="blocked-item"
        >
          <span class="blocked-name">{{ user.name }}</span>
          <el-button size="mini" @click="handleUnblock(user)">차단 해제</el-button>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import { UserModule } from '@/store/modules/user';
import { getWallet } from '@/api/cash';
import { getMyTeams, checkMembershipStatus, requestLeaveTeam } from '@/api/team';
import { getMyFeeStatus, TeamFeeStatusResponse } from '@/api/teamFee';
import { getTeamMannerScore } from '@/api/mannerRating';
import { getUserInfo, withdrawUser } from '@/api/user';
import { getBlockedUsers, unblockUser } from '@/api/report';
import { getMyMatchApplications } from '@/api/match';
import { getMyLeagueMatchApplications } from '@/api/league';
import { getToken, getTokenInfo } from '@/utils/cookies';

@Component({
  name: 'MyPage',
})
export default class MyPage extends Vue {
  private userModule = UserModule;

  private userProfile = {
    name: '',
  };

  private userStats = {
    matches: 0,
    mannerscore: 0,
    team: '-' as number | string,
    teamLabel: '소속 팀',
  };

  private userWallet = {
    points: 0,
  };

  private isLoadingStats = true;

  private isLoadingTeam = true;

  private isLoadingMatches = true;

  private myTeamCode = ''

  private isJoinPending = false

  private myTeamUid = ''

  private isTeamOwner = false

  private withdrawDialogVisible = false;

  private blockedDialogVisible = false;

  private isBlockedLoading = false;

  private blockedUsers: { userUid: string, name: string }[] = [];

  private withdrawReason = '';

  private withdrawAgreed = false;

  private isWithdrawing = false;

  private isLeavePending = false;

  private feeStatus: TeamFeeStatusResponse | null = null;

  get showFeeMenuItem(): boolean {
    return !!(this.feeStatus && (this.feeStatus.paymentPending || this.feeStatus.subscriptionStatus));
  }

  async mounted() {
    // 마이페이지 헤더 배경색 설정을 위한 클래스 추가
    const mainLayout = document.querySelector('.main-layout');
    if (mainLayout) {
      mainLayout.classList.add('mypage-active');
    }

    // 토큰이 있으면 사용자 정보가 로드될 때까지 대기
    const token = getToken();
    if (token && !this.userModule.isLogin) {
      // permission.ts에서 GetUserInfo()를 호출했으므로 잠시 대기
      await new Promise((resolve) => setTimeout(resolve, 100));
    }

    // 로그인 상태 체크 (토큰도 없고 로그인도 안 되어 있으면)
    if (!token && !this.userModule.isLogin) {
      this.$message.warning('로그인이 필요한 페이지입니다.');
      this.$router.replace({ name: 'Login' });
      return;
    }

    // Store에 저장된 기본 정보 먼저 반영
    if (this.userModule.infoName) {
      this.userProfile.name = this.userModule.infoName;
    }

    await this.loadUserData();
  }

  beforeDestroy(): void {
    // 페이지 벗어날 때 클래스 제거
    const mainLayout = document.querySelector('.main-layout');
    if (mainLayout) {
      mainLayout.classList.remove('mypage-active');
    }
  }

  private async loadUserData(): Promise<void> {
    try {
      // 사용자 프로필 정보 로드 (API → Store → JWT 순으로 fallback)
      let userPoint = 0;
      try {
        const userInfoResponse = await getUserInfo();
        if (userInfoResponse.data) {
          this.userProfile.name = userInfoResponse.data.actualName || userInfoResponse.data.name || '';
          userPoint = userInfoResponse.data.point || 0;
        }
      } catch (infoError) {
        console.warn('사용자 정보 API 호출 실패, Store 데이터 사용:', infoError);
      }

      // API로 이름을 못 가져온 경우 Store fallback
      if (!this.userProfile.name && this.userModule.infoName) {
        this.userProfile.name = this.userModule.infoName;
      }

      // 여전히 이름이 없으면 JWT에서 시도
      if (!this.userProfile.name) {
        try {
          const tokenData: any = getTokenInfo();
          if (tokenData && tokenData.name) {
            this.userProfile.name = tokenData.name;
          }
        } catch (e) {
          // JWT 디코딩 실패 시 무시
        }
      }

      // 매너 점수는 팀 정보 로드 후에 가져옴 (팀 UID 필요)
      this.isLoadingStats = true;

      // 지갑 정보 로드 (캐시 지갑 → User.point fallback)
      try {
        const walletResponse = await getWallet();
        if (walletResponse.data) {
          this.userWallet.points = walletResponse.data.balance || 0;
        }
      } catch (walletError) {
        console.warn('지갑 정보 로드 실패, User.point 사용:', walletError);
        this.userWallet.points = userPoint;
      }

      // 내 팀 정보 로드
      try {
        const teamsResponse = await getMyTeams();
        const teamData = teamsResponse.data;
        // /api/team/my 는 단일 객체 또는 배열을 반환할 수 있음
        let team = null;
        if (Array.isArray(teamData)) {
          team = teamData.length > 0 ? teamData[0] : null;
        } else {
          team = teamData;
        }
        if (team && team.name) {
          this.userStats.team = team.name;
          this.myTeamCode = team.teamCode || team.uid || '';
          this.myTeamUid = team.uid || '';
          // 팀을 생성했는지 / 탈퇴 신청 중인지 확인
          try {
            const statusResponse = await checkMembershipStatus();
            const statusData = statusResponse.data as any;
            const hasCreatedTeam = statusData.hasCreatedTeam || false;
            this.isTeamOwner = hasCreatedTeam;
            this.isLeavePending = statusData.leavePending || false;
            if (hasCreatedTeam) {
              this.userStats.teamLabel = '나의 팀';
            } else {
              this.userStats.teamLabel = '소속 팀';
            }
          } catch (statusError) {
            console.warn('팀 생성 여부 확인 실패:', statusError);
            this.userStats.teamLabel = '소속 팀';
          }
          // 팀 매너 점수 로드 (manner_rating 테이블 기반)
          const teamUid = team.uid || '';
          if (teamUid) {
            try {
              const mannerRes = await getTeamMannerScore(teamUid);
              if (mannerRes.data) {
                this.userStats.mannerscore = mannerRes.data.averageScore || 0;
              }
            } catch (mannerErr) {
              console.warn('팀 매너 점수 로드 실패:', mannerErr);
              this.userStats.mannerscore = 0;
            }
          }
        } else {
          this.userStats.team = '-';
          this.userStats.teamLabel = '소속 팀';
          this.userStats.mannerscore = 0;
          // 가입 신청 후 승인 전이면 '-'·'소속된 팀이 없습니다' 대신 대기 중으로 안내(2026-12-07)
          try {
            const statusRes = await checkMembershipStatus();
            this.isJoinPending = !!(statusRes.data as any)?.hasPendingRequest;
            if (this.isJoinPending) this.userStats.team = '가입 대기 중';
          } catch (statusError) {
            console.warn('가입 대기 여부 확인 실패:', statusError);
          }
        }
      } catch (teamError) {
        console.warn('팀 정보 로드 실패:', teamError);
        this.userStats.team = '-';
        this.userStats.teamLabel = '소속 팀';
        this.userStats.mannerscore = 0;
      } finally {
        this.isLoadingTeam = false;
        this.isLoadingStats = false;
      }

      // 정기결제 상태 로드 — PAYMENT_PENDING(정기결제 등록 대기)은 getMyTeams()에 안 잡히므로 별도 조회
      try {
        const feeRes = await getMyFeeStatus();
        this.feeStatus = feeRes.data;
      } catch (feeError) {
        console.warn('정기결제 상태 로드 실패:', feeError);
      }

      // 참여 경기수 로드 — 소속 팀이 없으면 0 (팀 삭제 후 초기화)
      try {
        if (!this.myTeamCode) {
          this.userStats.matches = 0;
        } else {
          const [matchesResponse, leagueMatchesResponse] = await Promise.allSettled([
            getMyMatchApplications(),
            getMyLeagueMatchApplications(),
          ]);
          const normalMatches = matchesResponse.status === 'fulfilled' && Array.isArray(matchesResponse.value.data)
            ? matchesResponse.value.data.filter((a: any) => a.matchStatus === 'COMPLETED').length
            : 0;
          const leagueMatches = leagueMatchesResponse.status === 'fulfilled' && Array.isArray(leagueMatchesResponse.value.data)
            ? leagueMatchesResponse.value.data.filter((a: any) => a.matchStatus === 'COMPLETED').length
            : 0;
          this.userStats.matches = normalMatches + leagueMatches;
        }
      } catch (matchError) {
        console.warn('경기 정보 로드 실패:', matchError);
      } finally {
        this.isLoadingMatches = false;
      }
    } catch (error) {
      console.error('사용자 데이터 로드 실패:', error);
      this.$message.error('사용자 정보를 불러오는데 실패했습니다.');
    }
  }

  private formatCurrency(value: number): string {
    return value.toLocaleString('ko-KR');
  }

  private editProfile(): void {
    this.$router.push({ name: 'ProfileEdit' });
  }

  private chargePoints(): void {
    this.$router.push({ name: 'CashCharge' });
  }

  private navigateTo(name: string): void {
    const routeMap: Record<string, string> = {
      'my-matches': 'MyApplications',
      'sponsor-apply': 'SponsorApply',
      faq: 'Faq',
      notice: 'Notice',
      'business-info': 'BusinessInfo',
      terms: 'Terms',
      privacy: 'Privacy',
      'refund-policy': 'RefundPolicy',
      'service-info': 'ServiceInfo',
      'team-fee-manage': 'TeamFeeManage',
    };
    const routeName = routeMap[name];
    if (routeName) {
      this.$router.push({ name: routeName });
    } else {
      this.$message.info('준비중입니다.');
    }
  }

  private goToMyTeam(): void {
    if (this.myTeamCode) {
      this.$router.push({ name: 'TeamPage', params: { teamCode: this.myTeamCode } });
    } else if (this.isJoinPending) {
      this.$router.push('/pending-approval');
    } else {
      this.$message.info('소속된 팀이 없습니다.');
    }
  }

  private navigateToCashHistory(): void {
    this.$router.push({ name: 'CashHistory' });
  }

  private openGuideDetail(): void {
    this.$router.push({ name: 'Guide' });
  }

  private handleLeaveTeam(): void {
    this.$confirm(
      '팀 탈퇴를 신청하시겠습니까? 운영자의 승인 후 탈퇴가 완료됩니다.',
      '팀 탈퇴 신청',
      {
        confirmButtonText: '신청',
        cancelButtonText: '취소',
        type: 'warning',
      },
    ).then(async () => {
      try {
        await requestLeaveTeam(this.myTeamUid);
        this.$message.success('탈퇴 신청이 완료되었습니다. 운영자 승인을 기다려주세요.');
        this.isLeavePending = true;
      } catch (error) {
        this.$message.error(error?.response?.data?.message || '탈퇴 신청에 실패했습니다.');
      }
    }).catch(() => { /* 취소 */ });
  }

  private async openBlockedDialog(): Promise<void> {
    this.blockedDialogVisible = true;
    this.isBlockedLoading = true;
    try {
      const res = await getBlockedUsers();
      this.blockedUsers = res.data || [];
    } catch (e) {
      this.blockedUsers = [];
    } finally {
      this.isBlockedLoading = false;
    }
  }

  private async handleUnblock(user: { userUid: string, name: string }): Promise<void> {
    try {
      await unblockUser(user.userUid);
      this.blockedUsers = this.blockedUsers.filter((u) => u.userUid !== user.userUid);
      this.$message.success('차단을 해제했습니다.');
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '차단 해제에 실패했습니다.');
    }
  }

  private openWithdrawDialog(): void {
    this.withdrawReason = '';
    this.withdrawAgreed = false;
    this.withdrawDialogVisible = true;
  }

  private async submitWithdraw(): Promise<void> {
    this.isWithdrawing = true;
    try {
      await withdrawUser({ reason: this.withdrawReason.trim() });
      this.withdrawDialogVisible = false;
      // 서버에서 토큰·FCM 토큰을 이미 삭제했으므로 로컬 세션만 정리
      await this.userModule.LogOut();
      this.$message.success('회원 탈퇴가 완료되었습니다. 그동안 이용해 주셔서 감사합니다.');
      this.$router.push({ name: 'Login' });
    } catch (error: any) {
      this.$message.error(error?.response?.data?.message || '회원 탈퇴에 실패했습니다.');
    } finally {
      this.isWithdrawing = false;
    }
  }

  private logout(): void {
    this.$confirm('로그아웃하시겠습니까?', '확인', {
      confirmButtonText: '로그아웃',
      cancelButtonText: '취소',
      type: 'warning',
    })
      .then(async () => {
        try {
          // Vuex 로그아웃 액션 실행 (토큰 및 세션 정보 삭제)
          await this.userModule.LogOut();
          this.$message.success('로그아웃되었습니다.');
          // 로그인 페이지로 이동
          this.$router.push({ name: 'Login' });
        } catch (error) {
          console.error('로그아웃 실패:', error);
          this.$message.error('로그아웃에 실패했습니다.');
        }
      })
      .catch(() => {
        // 취소 시 아무 작업 없음
      });
  }
}
</script>

<style scoped>
.blocked-empty {
  text-align: center;
  color: #999;
  padding: 20px 0;
}

.blocked-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 0;
  border-bottom: 1px solid #eee;
}

.blocked-name {
  font-size: 17px;
}

/* Styles are in style.css */
.withdraw-item .menu-text {
  color: #999;
}

.withdraw-notice {
  margin: 0 0 14px;
  padding-left: 18px;
  font-size: 16px;
  line-height: 1.7;
  color: #555;
}

.withdraw-notice strong {
  color: #f56c6c;
}

.withdraw-agree {
  margin-top: 12px;
  white-space: normal;
}

.withdraw-blocked {
  font-size: 16px;
  line-height: 1.7;
  color: #555;
}
</style>
