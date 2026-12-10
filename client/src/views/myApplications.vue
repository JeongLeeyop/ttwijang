<template>
  <div class="applications-page">
    <!-- 헤더 -->
    <div class="page-header">
      <button class="btn-back" @click="$router.go(-1)">
        <i class="el-icon-arrow-left"></i>
      </button>
      <span class="page-title">신청 내역</span>
    </div>

    <!-- 탭 -->
    <div class="tab-bar">
      <button
        class="tab-btn"
        :class="{ active: activeTab === 'match' }"
        @click="activeTab = 'match'"
      >
        매치
      </button>
      <button
        class="tab-btn"
        :class="{ active: activeTab === 'guest' }"
        @click="activeTab = 'guest'"
      >
        게스트
      </button>
      <button
        class="tab-btn"
        :class="{ active: activeTab === 'league' }"
        @click="activeTab = 'league'"
      >
        리그
      </button>
      <button
        class="tab-btn"
        :class="{ active: activeTab === 'team' }"
        @click="activeTab = 'team'"
      >
        팀
      </button>
      <div class="tab-indicator" :class="activeTab"></div>
    </div>

    <!-- 로딩 -->
    <div v-if="isLoading" class="state-center">
      <div class="spinner"></div>
    </div>

    <!-- 매치 탭 -->
    <div v-else-if="activeTab === 'match'" class="list-wrap">
      <div v-if="matchApplications.length === 0" class="state-center">
        <div class="empty-icon"><i class="el-icon-football"></i></div>
        <p class="empty-text">신청한 매치가 없습니다</p>
      </div>
      <div v-else class="card-list">
        <div
          v-for="(item, idx) in matchApplications"
          :key="item.applicationUid"
          class="app-card"
          :style="{ animationDelay: idx * 40 + 'ms' }"
          @click="goToMatch(item.matchUid)"
        >
          <div class="card-top">
            <div class="team-name">{{ item.hostTeamName }}</div>
            <span class="status-chip" :class="appStatusClass(item)">
              {{ appStatusLabel(item) }}
            </span>
          </div>
          <div class="card-mid">
            <div class="info-row">
              <i class="el-icon-location-outline"></i>
              <span>{{ item.stadiumName }}</span>
            </div>
            <div class="info-row">
              <i class="el-icon-date"></i>
              <span>{{ item.matchDate }} {{ hhmm(item.matchTime) }}</span>
            </div>
            <div class="info-row">
              <i class="el-icon-trophy"></i>
              <span>{{ matchTypeLabel(item.matchType) }} · {{ matchFormatLabel(item.matchFormat) }}</span>
            </div>
          </div>
          <div class="card-bottom">
            <span class="applied-at">신청일 {{ formatDate(item.appliedAt) }}</span>
            <button
              v-if="isCancellable(item)"
              class="btn-cancel-app"
              @click="handleCancelApplication(item, $event)"
            >신청 취소</button>
            <i v-else class="el-icon-arrow-right"></i>
          </div>
        </div>
      </div>
    </div>

    <!-- 게스트 탭 (게스트 신청 내역) -->
    <div v-else-if="activeTab === 'guest'" class="list-wrap">
      <div v-if="guestApplications.length === 0" class="state-center">
        <div class="empty-icon"><i class="el-icon-user"></i></div>
        <p class="empty-text">신청한 게스트가 없습니다</p>
      </div>
      <div v-else class="card-list">
        <div
          v-for="(item, idx) in guestApplications"
          :key="item.uid"
          class="app-card"
          :style="{ animationDelay: idx * 40 + 'ms' }"
          @click="goToGuest(item.recruitmentUid)"
        >
          <div class="card-top">
            <div class="team-name">{{ item.teamName || '게스트 모집' }}</div>
            <span class="status-chip" :class="guestStatusClass(item)">
              {{ guestStatusLabel(item) }}
            </span>
          </div>
          <div class="card-mid">
            <div class="info-row">
              <i class="el-icon-location-outline"></i>
              <span>{{ item.stadiumName }}</span>
            </div>
            <div class="info-row">
              <i class="el-icon-date"></i>
              <span>{{ item.matchDate }} {{ hhmm(item.matchTime) }}</span>
            </div>
            <div class="info-row">
              <i class="el-icon-wallet"></i>
              <span>참가비 {{ item.fee ? `${formatNumber(item.fee)}원` : '무료' }}</span>
            </div>
          </div>
          <div class="card-bottom">
            <span class="applied-at">신청일 {{ formatDate(item.createdDate) }}</span>
            <button
              v-if="isGuestCancellable(item)"
              class="btn-cancel-app"
              @click="handleCancelGuestApplication(item, $event)"
            >신청 취소</button>
            <i v-else class="el-icon-arrow-right"></i>
          </div>
        </div>
      </div>
    </div>

    <!-- 리그 탭 (리그 경기 참가 내역) -->
    <div v-else-if="activeTab === 'league'" class="list-wrap">
      <div v-if="leagueApplications.length === 0" class="state-center">
        <div class="empty-icon"><i class="el-icon-s-flag"></i></div>
        <p class="empty-text">신청한 리그 경기가 없습니다</p>
      </div>
      <div v-else class="card-list">
        <div
          v-for="(item, idx) in leagueApplications"
          :key="item.applicationUid"
          class="app-card"
          :style="{ animationDelay: idx * 40 + 'ms' }"
          @click="goToLeagueMatch(item.leagueMatchUid)"
        >
          <div class="card-top">
            <div class="team-name">{{ item.leagueName }}</div>
            <span class="status-chip" :class="leagueAppStatusClass(item)">
              {{ leagueAppStatusLabel(item) }}
            </span>
          </div>
          <div class="card-mid">
            <div class="info-row">
              <i class="el-icon-football"></i>
              <span>{{ item.homeTeamName }} vs {{ item.awayTeamName }}</span>
            </div>
            <div class="info-row">
              <i class="el-icon-location-outline"></i>
              <span>{{ item.stadiumName }}</span>
            </div>
            <div class="info-row">
              <i class="el-icon-date"></i>
              <span>{{ item.matchDate }} {{ formatTime(item.matchTime) }}</span>
            </div>
          </div>
          <div class="card-bottom">
            <span class="applied-at">신청일 {{ formatDate(item.appliedAt) }}</span>
            <button
              v-if="isLeagueCancellable(item)"
              class="btn-cancel-app"
              @click="handleCancelLeagueApplication(item, $event)"
            >신청 취소</button>
            <i v-else class="el-icon-arrow-right"></i>
          </div>
        </div>
      </div>
    </div>

    <!-- 팀 탭 (가입 신청/소속 현황) -->
    <div v-else class="list-wrap">
      <div v-if="isTeamStatusLoading" class="state-center">
        <div class="spinner"></div>
      </div>

      <div v-else-if="!teamStatus || teamStatus.status === 'NONE'" class="state-center">
        <div class="empty-icon"><i class="el-icon-user"></i></div>
        <p class="empty-text">가입한 팀이 없습니다</p>
        <button class="btn-find-team" @click="goToTeamRecruit">팀 찾아보기</button>
      </div>

      <div v-else class="team-status-card">
        <div class="team-status-badge" :class="teamStatusBadgeClass">
          <i :class="teamStatusIcon"></i>
          <span>{{ teamStatusLabel }}</span>
        </div>

        <div class="team-card-header">
          <div class="team-logo-wrap">
            <img
              :src="(teamStatus.teamLogoUrl || defaultTeamLogo) | thumb"
              :alt="teamStatus.teamName || ''"
              class="team-logo-img"
            >
          </div>
          <div class="team-info">
            <h3 class="team-name">{{ teamStatus.teamName }}</h3>
            <div class="team-meta">
              <span v-if="teamStatus.region" class="meta-item">
                <i class="el-icon-location-outline"></i>
                {{ teamStatus.region }}
              </span>
              <span v-if="teamStatus.memberCount != null" class="meta-item">
                <i class="el-icon-user"></i>
                {{ teamStatus.memberCount }}명
              </span>
            </div>
          </div>
        </div>

        <!-- 결제 대기(가입비/월회비) -->
        <div v-if="teamStatus.status === 'PAYMENT_PENDING'" class="fee-steps">
          <p class="team-status-desc">아래 결제를 완료해야 가입이 확정됩니다.</p>
          <div v-if="teamStatus.joinFee" class="fee-step">
            <div class="fee-step-info">
              <span class="fee-step-label">가입비 (1회)</span>
              <span class="fee-step-amount">{{ formatNumber(teamStatus.joinFee) }}원</span>
            </div>
            <span v-if="!teamStatus.joinFeeRequired" class="fee-step-done">결제완료</span>
          </div>
          <div v-if="teamStatus.monthlyFee" class="fee-step">
            <div class="fee-step-info">
              <span class="fee-step-label">월 회비 (정기결제)</span>
              <span class="fee-step-amount">월 {{ formatNumber(teamStatus.monthlyFee) }}원</span>
            </div>
            <span v-if="!teamStatus.monthlyFeeRequired" class="fee-step-done">등록완료</span>
          </div>
          <button class="btn-complete-join" @click="goToTeamFeeManage">
            가입 신청 완료하기
          </button>
          <button class="btn-cancel-app-wide" @click="handleCancelTeamApplication">
            가입 신청 취소
          </button>
        </div>

        <!-- 운영자 승인 대기 -->
        <div v-else-if="teamStatus.status === 'PENDING'" class="team-status-body">
          <p class="team-status-desc">팀 운영자가 가입 신청을 확인하고 있습니다.</p>
          <div class="info-row">
            <span class="info-label">신청일</span>
            <span class="info-value">{{ formatDateTime(teamStatus.appliedDate) }}</span>
          </div>
          <button class="btn-cancel-app-wide" @click="handleCancelTeamApplication">
            가입 신청 취소
          </button>
        </div>

        <!-- 탈퇴 신청 중 -->
        <div v-else-if="teamStatus.status === 'LEAVE_PENDING'" class="team-status-body">
          <p class="team-status-desc">팀 탈퇴 신청을 운영자가 확인하고 있습니다.</p>
        </div>

        <!-- 정상 소속 -->
        <div v-else class="team-status-body">
          <p class="team-status-desc">이미 소속된 팀이 있습니다.</p>
          <button class="btn-complete-join" @click="goToTeamPage">팀 페이지로 이동</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
import { hhmm } from '@/utils/time';
import { Vue, Component, Watch } from 'vue-property-decorator';
import { getMyMatchApplications, cancelMyMatchApplication, getMatchConfig } from '@/api/match';
import { getMyLeagueMatchApplications, cancelLeagueMatchApplication } from '@/api/league';
import { getMyApplicationStatus, cancelJoinRequest, MyApplicationStatus } from '@/api/team';
import { getMyGuestApplications, cancelMyGuestApplication, GuestApplication } from '@/api/guest';

interface LeagueMatchApplicationItem {
  applicationUid: string
  leagueMatchUid: string
  leagueName: string
  homeTeamName: string
  awayTeamName: string
  stadiumName: string
  matchDate: string
  matchTime: string
  matchStatus: string
  applicationStatus: string
  appliedAt: string
}

interface MatchApplication {
  applicationUid: string
  matchUid: string
  hostTeamName: string
  stadiumName: string
  matchDate: string
  matchTime: string
  matchType: string
  matchFormat: string
  matchStatus: string
  applicationStatus: string
  appliedAt: string
}

@Component
export default class MyApplicationsPage extends Vue {
  private hhmm = hhmm;

  private activeTab: 'match' | 'guest' | 'league' | 'team' = 'match';

  private guestApplications: GuestApplication[] = [];

  private guestLoaded = false;

  private isLoading = false;

  private matchApplications: MatchApplication[] = [];

  private leagueApplications: LeagueMatchApplicationItem[] = [];

  private cancelDaysBeforeMatch = 1;

  private isTeamStatusLoading = false;

  private teamStatus: MyApplicationStatus | null = null;

  private teamStatusLoaded = false;

  get defaultTeamLogo(): string {
    return 'https://ui-avatars.com/api/?name=T&background=061da1&color=fff&size=60';
  }

  get teamStatusLabel(): string {
    const map: Record<string, string> = {
      PENDING: '승인 대기중',
      PAYMENT_PENDING: '결제 필요',
      APPROVED: '가입 완료',
      LEAVE_PENDING: '탈퇴 신청 중',
    };
    return this.teamStatus ? (map[this.teamStatus.status] || '') : '';
  }

  get teamStatusBadgeClass(): string {
    const map: Record<string, string> = {
      PENDING: 'badge-pending',
      PAYMENT_PENDING: 'badge-payment',
      APPROVED: 'badge-approved',
      LEAVE_PENDING: 'badge-leave',
    };
    return this.teamStatus ? (map[this.teamStatus.status] || '') : '';
  }

  get teamStatusIcon(): string {
    const map: Record<string, string> = {
      PENDING: 'el-icon-time',
      PAYMENT_PENDING: 'el-icon-bank-card',
      APPROVED: 'el-icon-circle-check',
      LEAVE_PENDING: 'el-icon-time',
    };
    return this.teamStatus ? (map[this.teamStatus.status] || 'el-icon-info') : 'el-icon-info';
  }

  created(): void {
    this.loadData();
  }

  @Watch('activeTab')
  onTabChange(): void {
    if (this.activeTab === 'guest' && !this.guestLoaded) {
      this.loadGuests();
    }
    if (this.activeTab === 'league' && this.leagueApplications.length === 0) {
      this.loadLeagues();
    }
    if (this.activeTab === 'team' && !this.teamStatusLoaded) {
      this.loadTeamStatus();
    }
  }

  private async loadData(): Promise<void> {
    this.isLoading = true;
    try {
      await Promise.all([this.loadMatches(), this.loadMatchConfig()]);
    } finally {
      this.isLoading = false;
    }
  }

  private async loadMatchConfig(): Promise<void> {
    try {
      const res = await getMatchConfig();
      this.cancelDaysBeforeMatch = res.data?.cancelDaysBeforeMatch ?? 1;
    } catch (e) {
      // 기본값 유지
    }
  }

  private async loadMatches(): Promise<void> {
    try {
      const res = await getMyMatchApplications();
      const sortKey = (i: any) => `${i.matchDate || '9999-12-31'} ${i.matchTime || '99:99'}`;
      this.matchApplications = (res.data || []).slice().sort((a: any, b: any) => sortKey(a).localeCompare(sortKey(b)));
    } catch (e) {
      // ignore
    }
  }

  private async loadGuests(): Promise<void> {
    this.isLoading = true;
    try {
      const res = await getMyGuestApplications();
      const sortKey = (i: any) => `${i.matchDate || '9999-12-31'} ${i.matchTime || '99:99'}`;
      this.guestApplications = (res.data || []).slice().sort((a: any, b: any) => sortKey(a).localeCompare(sortKey(b)));
      this.guestLoaded = true;
    } catch (e) {
      // ignore
    } finally {
      this.isLoading = false;
    }
  }

  private goToGuest(recruitmentUid: string): void {
    this.$router.push({ path: `/match-detail/${recruitmentUid}`, query: { type: 'guest' } });
  }

  private isGuestCancellable(item: GuestApplication): boolean {
    if (item.status !== 'APPROVED') return false;
    if (item.recruitmentStatus !== 'RECRUITING' && item.recruitmentStatus !== 'COMPLETED') return false;
    if (!item.matchDate) return false;
    return this.isAfterCancelDeadline(item.matchDate);
  }

  private guestStatusClass(item: GuestApplication): string {
    if (item.status === 'CANCELLED' || item.status === 'REJECTED' || item.recruitmentStatus === 'CANCELLED') {
      return 'status-cancelled';
    }
    if (item.recruitmentStatus === 'EXPIRED') return 'status-completed';
    return 'status-matched';
  }

  private guestStatusLabel(item: GuestApplication): string {
    if (item.recruitmentStatus === 'CANCELLED') return '모집 취소';
    if (item.status === 'CANCELLED') return '취소 완료';
    if (item.status === 'REJECTED') return '신청 거절';
    if (item.status === 'PENDING') return '승인 대기';
    if (item.recruitmentStatus === 'EXPIRED' || this.isPast(item.matchDate)) return '경기 종료';
    return '참가 확정';
  }

  private isPast(matchDate?: string): boolean {
    if (!matchDate) return false;
    const d = new Date();
    const today = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
    return String(matchDate).slice(0, 10) < today;
  }

  private async handleCancelGuestApplication(item: GuestApplication, event: Event): Promise<void> {
    event.stopPropagation();
    const feeText = item.fee ? ` 참가비 ${this.formatNumber(item.fee)}원은 캐시로 환불됩니다.` : '';
    try {
      await this.$confirm(
        `경기 ${this.cancelDaysBeforeMatch}일 전까지만 취소 가능합니다.${feeText} 게스트 신청을 취소하시겠습니까?`,
        '게스트 신청 취소',
        { confirmButtonText: '취소하기', cancelButtonText: '닫기', type: 'warning' },
      );
    } catch {
      return;
    }
    try {
      await cancelMyGuestApplication(item.recruitmentUid);
      this.$message.success('게스트 신청이 취소되었습니다.');
      await this.loadGuests();
    } catch (e: any) {
      this.$message.error(e?.response?.data?.message || '취소 중 오류가 발생했습니다.');
    }
  }

  private async loadLeagues(): Promise<void> {
    this.isLoading = true;
    try {
      const res = await getMyLeagueMatchApplications();
      const sortKey = (i: any) => `${i.matchDate || '9999-12-31'} ${i.matchTime || '99:99'}`;
      this.leagueApplications = (res.data || []).slice().sort((a: any, b: any) => sortKey(a).localeCompare(sortKey(b)));
    } catch (e) {
      // ignore
    } finally {
      this.isLoading = false;
    }
  }

  private goToMatch(matchUid: string): void {
    this.$router.push({ name: 'MatchDetail', params: { uid: matchUid } });
  }

  /**
   * 서버와 같은 날짜 단위 비교 — 경기일 > (오늘 + N일). 예전엔 new Date('YYYY-MM-DD')(=오전 9시)와 현재 시각을 비교해
   * 오전 9시 전에는 취소 버튼이 보이는데 누르면 "취소 기한이 지났습니다"로 실패했다.
   */
  private isAfterCancelDeadline(matchDate: string): boolean {
    const d = new Date();
    d.setDate(d.getDate() + this.cancelDaysBeforeMatch);
    const deadline = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
    return String(matchDate).slice(0, 10) > deadline;
  }

  private isCancellable(item: MatchApplication): boolean {
    if (item.applicationStatus !== 'APPROVED') return false;
    if (item.matchStatus !== 'RECRUITING' && item.matchStatus !== 'MATCHED') return false;
    if (!item.matchDate) return false;
    return this.isAfterCancelDeadline(item.matchDate);
  }

  private async handleCancelApplication(item: MatchApplication, event: Event): Promise<void> {
    event.stopPropagation();
    try {
      await this.$confirm(
        `경기 ${this.cancelDaysBeforeMatch}일 전까지만 취소 가능합니다. 신청을 취소하시겠습니까?`,
        '신청 취소',
        { confirmButtonText: '취소하기', cancelButtonText: '닫기', type: 'warning' },
      );
    } catch {
      return;
    }
    try {
      await cancelMyMatchApplication(item.matchUid);
      this.$message.success('신청이 취소되었습니다.');
      await this.loadMatches();
    } catch (e: any) {
      this.$message.error(e?.response?.data?.message || '취소 중 오류가 발생했습니다.');
    }
  }

  private formatDate(dateStr: string): string {
    if (!dateStr) return '';
    return dateStr.substring(0, 10);
  }

  private matchStatusClass(status: string): string {
    const map: Record<string, string> = {
      RECRUITING: 'status-recruiting',
      MATCHED: 'status-matched',
      COMPLETED: 'status-completed',
      CANCELLED: 'status-cancelled',
    };
    return map[status] || '';
  }

  private matchStatusLabel(status: string): string {
    const map: Record<string, string> = {
      RECRUITING: '모집 중',
      MATCHED: '매칭 완료',
      COMPLETED: '경기 종료',
      CANCELLED: '취소됨',
    };
    return map[status] || status;
  }

  private appStatusClass(item: MatchApplication): string {
    if (item.applicationStatus === 'CANCELLED' || item.applicationStatus === 'REJECTED') {
      return 'status-cancelled';
    }
    return this.matchStatusClass(item.matchStatus);
  }

  private appStatusLabel(item: MatchApplication): string {
    if (item.applicationStatus === 'CANCELLED') return '취소 완료';
    if (item.applicationStatus === 'REJECTED') return '신청 거절';
    return this.matchStatusLabel(item.matchStatus);
  }

  private leagueAppStatusClass(item: LeagueMatchApplicationItem): string {
    if (item.applicationStatus === 'CANCELLED') return 'status-cancelled';
    const map: Record<string, string> = {
      SCHEDULED: 'status-recruiting',
      IN_PROGRESS: 'status-matched',
      COMPLETED: 'status-completed',
      CANCELLED: 'status-cancelled',
    };
    return map[item.matchStatus] || '';
  }

  private leagueAppStatusLabel(item: LeagueMatchApplicationItem): string {
    if (item.applicationStatus === 'CANCELLED') return '취소 완료';
    const map: Record<string, string> = {
      SCHEDULED: '경기 예정',
      IN_PROGRESS: '경기 중',
      COMPLETED: '경기 종료',
      CANCELLED: '경기 취소',
    };
    return map[item.matchStatus] || item.matchStatus;
  }

  private isLeagueCancellable(item: LeagueMatchApplicationItem): boolean {
    if (item.applicationStatus !== 'APPROVED') return false;
    if (item.matchStatus !== 'SCHEDULED') return false;
    if (!item.matchDate) return false;
    return this.isAfterCancelDeadline(item.matchDate);
  }

  private async handleCancelLeagueApplication(
    item: LeagueMatchApplicationItem,
    event: Event,
  ): Promise<void> {
    event.stopPropagation();
    try {
      await this.$confirm(
        `경기 ${this.cancelDaysBeforeMatch}일 전까지만 취소 가능합니다. 신청을 취소하시겠습니까?`,
        '신청 취소',
        { confirmButtonText: '취소하기', cancelButtonText: '닫기', type: 'warning' },
      );
    } catch {
      return;
    }
    try {
      await cancelLeagueMatchApplication(item.leagueMatchUid);
      this.$message.success('신청이 취소되었습니다.');
      await this.loadLeagues();
    } catch (e: any) {
      this.$message.error(e?.response?.data?.message || '취소 중 오류가 발생했습니다.');
    }
  }

  private async loadTeamStatus(): Promise<void> {
    this.isTeamStatusLoading = true;
    try {
      const res = await getMyApplicationStatus();
      this.teamStatus = res.data;
      this.teamStatusLoaded = true;
    } catch (e) {
      // ignore
    } finally {
      this.isTeamStatusLoading = false;
    }
  }

  // 연타 방지(2026-12-04) — 진행 중에 다시 누르면 무시. 예전엔 빠르게 두 번 누르면 같은 요청이 두 번 나갔다
  private handleCancelTeamApplicationBusy = false;

  private async handleCancelTeamApplication(): Promise<void> {
    if (this.handleCancelTeamApplicationBusy) return;
    this.handleCancelTeamApplicationBusy = true;
    try {
      await this.handleCancelTeamApplicationOnce();
    } finally {
      this.handleCancelTeamApplicationBusy = false;
    }
  }

  private async handleCancelTeamApplicationOnce(): Promise<void> {
    try {
      await this.$confirm(
        '가입 신청을 정말 취소하시겠습니까?',
        '신청 취소',
        { confirmButtonText: '취소하기', cancelButtonText: '돌아가기', type: 'warning' },
      );
    } catch {
      return;
    }
    try {
      await cancelJoinRequest();
      this.$message.success('가입 신청이 취소되었습니다.');
      await this.loadTeamStatus();
    } catch (e: any) {
      this.$message.error(e?.response?.data?.message || '가입 신청 취소에 실패했습니다.');
    }
  }

  private goToTeamFeeManage(): void {
    this.$router.push({ name: 'TeamFeeManage' });
  }

  private goToTeamRecruit(): void {
    this.$router.push({ name: 'TeamRecruit' });
  }

  private goToTeamPage(): void {
    if (this.teamStatus?.teamCode) {
      this.$router.push({ name: 'TeamPage', params: { teamCode: this.teamStatus.teamCode } });
    }
  }

  private formatNumber(n: number): string {
    return n.toLocaleString();
  }

  private formatDateTime(dateStr: string | null): string {
    if (!dateStr) return '-';
    const date = new Date(dateStr);
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    const hour = String(date.getHours()).padStart(2, '0');
    const minute = String(date.getMinutes()).padStart(2, '0');
    return `${year}.${month}.${day} ${hour}:${minute}`;
  }

  private goToLeagueMatch(leagueMatchUid: string): void {
    this.$router.push({
      path: `/match-detail/${leagueMatchUid}`,
      query: { type: 'league' },
    });
  }

  private formatTime(time: string): string {
    if (!time) return '';
    if (typeof time === 'string' && time.includes(':')) {
      return time.substring(0, 5);
    }
    return time;
  }

  private matchTypeLabel(type: string): string {
    const map: Record<string, string> = { FRIENDLY: '친선', FREE: '자유' };
    return map[type] || type;
  }

  private matchFormatLabel(format: string): string {
    const map: Record<string, string> = {
      FOUR_VS_FOUR: '4vs4',
      FIVE_VS_FIVE: '5vs5',
      SIX_VS_SIX: '6vs6',
      SEVEN_VS_SEVEN: '7vs7',
    };
    return map[format] || format;
  }
}
</script>

<style scoped>
/* authLayout이 height:100vh + overflow:hidden 이라 페이지가 직접 스크롤 컨테이너가 돼야 함 */
.applications-page {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  background: #f4f6fb;
}

/* 헤더 */
.page-header {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px 20px;
  background: #fff;
  border-bottom: 1px solid #edf0f7;
  position: sticky;
  top: 0;
  z-index: 10;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
}

.btn-back {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: #f4f6fb;
  border: none;
  color: #3d4a6b;
  font-size: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.btn-back:active {
  background: #e8ecf5;
}

.page-title {
  font-size: 18px;
  font-weight: 700;
  color: #1a2340;
  letter-spacing: -0.3px;
  flex: 1;
  text-align: left;
}

/* 탭 */
.tab-bar {
  display: flex;
  position: relative;
  background: #fff;
  border-bottom: 1px solid #edf0f7;
}

.tab-btn {
  flex: 1;
  padding: 14px 0;
  border: none;
  background: transparent;
  font-size: 14px;
  font-weight: 600;
  color: #aab2cc;
  cursor: pointer;
  transition: color 0.2s;
}

.tab-btn.active {
  color: #3949ab;
}

.tab-indicator {
  position: absolute;
  bottom: 0;
  height: 2px;
  width: 25%;
  background: #3949ab;
  border-radius: 2px 2px 0 0;
  transition: left 0.25s cubic-bezier(0.4, 0, 0.2, 1);
}

.tab-indicator.match {
  left: 0;
}

.tab-indicator.guest {
  left: 25%;
}

.tab-indicator.league {
  left: 50%;
}

.tab-indicator.team {
  left: 75%;
}

/* 공통 상태 */
.state-center {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 80px 20px;
  gap: 16px;
}

.spinner {
  width: 36px;
  height: 36px;
  border: 3px solid #e8ecf5;
  border-top-color: #3949ab;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

.empty-icon {
  width: 64px;
  height: 64px;
  border-radius: 50%;
  background: #edf0f7;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 28px;
  color: #aab2cc;
}

.empty-text {
  font-size: 14px;
  color: #aab2cc;
  margin: 0;
}

/* 카드 목록 */
.list-wrap {
  padding: 20px 16px;
}

.card-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.app-card {
  background: #fff;
  border: 1px solid #edf0f7;
  border-radius: 16px;
  padding: 16px 18px;
  box-shadow: 0 2px 8px rgba(57, 73, 171, 0.04);
  animation: fadeUp 0.35s ease both;
  cursor: pointer;
  transition: border-color 0.18s, transform 0.18s;
}

.app-card:active {
  transform: scale(0.98);
  border-color: #c5cae9;
}

.league-card {
  cursor: default;
}

.league-card:active {
  transform: none;
  border-color: #edf0f7;
}

@keyframes fadeUp {
  from {
    opacity: 0;
    transform: translateY(10px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.team-name {
  font-size: 15px;
  font-weight: 700;
  color: #1a2340;
  letter-spacing: -0.3px;
}

.status-chip {
  font-size: 11px;
  font-weight: 700;
  padding: 3px 9px;
  border-radius: 20px;
}

.status-recruiting {
  background: #e8f5e9;
  color: #2e7d32;
}

.status-matched {
  background: #e8eaf6;
  color: #3949ab;
}

.status-completed {
  background: #f4f6fb;
  color: #6b7699;
}

.status-cancelled {
  background: #fce4ec;
  color: #c62828;
}

.rank-chip {
  font-size: 12px;
  font-weight: 700;
  background: linear-gradient(135deg, #3949ab, #5c6bc0);
  color: #fff;
  padding: 3px 10px;
  border-radius: 20px;
}

.card-mid {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: 12px;
}

.info-row {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  color: #6b7699;
}

.info-row i {
  font-size: 13px;
  color: #aab2cc;
  flex-shrink: 0;
}

.card-bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 10px;
  border-top: 1px solid #f0f2fa;
}

.applied-at {
  font-size: 12px;
  color: #aab2cc;
}

.card-bottom i {
  font-size: 13px;
  color: #c5cae9;
}

.btn-cancel-app {
  font-size: 12px;
  font-weight: 600;
  color: #c62828;
  background: #fce4ec;
  border: none;
  border-radius: 20px;
  padding: 4px 12px;
  cursor: pointer;
  transition: background 0.15s;
}

.btn-cancel-app:active {
  background: #f8bbd0;
}

/* 팀 탭 */
.btn-find-team {
  padding: 12px 32px;
  background: #061da1;
  color: #fff;
  border: none;
  border-radius: 10px;
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
}

.team-status-card {
  background: #fff;
  border-radius: 16px;
  padding: 20px;
  box-shadow: 0 2px 8px rgba(57, 73, 171, 0.04);
  animation: fadeUp 0.35s ease both;
}

.team-status-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 16px;
  border-radius: 20px;
  font-size: 13px;
  font-weight: 700;
  margin-bottom: 16px;
}

.badge-pending {
  background: #FFF3E0;
  color: #E65100;
}

.badge-payment {
  background: #e8eaf6;
  color: #3949ab;
}

.badge-approved {
  background: #e8f5e9;
  color: #2e7d32;
}

.badge-leave {
  background: #fce4ec;
  color: #c62828;
}

.team-card-header {
  display: flex;
  align-items: center;
  gap: 14px;
  padding-bottom: 16px;
  border-bottom: 1px solid #f0f2fa;
  margin-bottom: 16px;
}

.team-logo-wrap {
  width: 52px;
  height: 52px;
  border-radius: 50%;
  overflow: hidden;
  flex-shrink: 0;
  border: 2px solid #edf0f7;
}

.team-logo-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.team-info {
  flex: 1;
  min-width: 0;
}

.team-info .team-name {
  font-size: 16px;
  font-weight: 800;
  margin: 0 0 4px;
  text-align: left;
}

.team-meta {
  display: flex;
  gap: 12px;
}

.meta-item {
  font-size: 12px;
  color: #888;
  display: flex;
  align-items: center;
  gap: 3px;
}

.team-status-desc {
  font-size: 13px;
  color: #888;
  line-height: 1.6;
  margin: 0 0 14px;
}

.team-status-body .info-row {
  display: flex;
  justify-content: space-between;
  padding: 8px 0;
  border-bottom: 1px solid #f8f8f8;
  font-size: 13px;
}

.info-label {
  color: #888;
}

.info-value {
  color: #333;
  font-weight: 600;
}

.fee-steps {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.fee-step {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid #edf0f7;
  border-radius: 10px;
  background: #fafbfc;
}

.fee-step-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.fee-step-label {
  font-size: 12px;
  color: #888;
}

.fee-step-amount {
  font-size: 15px;
  font-weight: 700;
  color: #222;
}

.fee-step-done {
  font-size: 13px;
  font-weight: 600;
  color: #2e7d32;
  white-space: nowrap;
}

.btn-complete-join {
  width: 100%;
  padding: 14px;
  background: #061da1;
  color: #fff;
  border: none;
  border-radius: 10px;
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
  margin-top: 4px;
}

.btn-cancel-app-wide {
  width: 100%;
  padding: 12px;
  background: #fff;
  color: #c62828;
  border: 1px solid #fce4ec;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  margin-top: 8px;
}
</style>
