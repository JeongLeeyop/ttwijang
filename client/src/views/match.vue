<template>
  <div class="main league-page match-page">
    <div class="background-wave"></div>
    <!-- Content -->
    <div class="content">
      <!-- Team Cards Section -->
      <div class="team-section">
        <!-- Loading State for Team Section -->
        <div v-if="isInitialLoading" class="loading-container">
          <i class="el-icon-loading loading-icon"></i>
          <p class="loading-text">팀 정보를 불러오는 중...</p>
        </div>

        <!-- Team Section Content -->
        <template v-else>
          <h2 class="section-title">나의 팀을 만들어 보세요!</h2>
          <el-button
            :class="{ 'team-enter-button': myTeamInfo !== null }"
            style="margin-bottom: 15px;"
            @click="myTeamInfo ? enterMyTeam() : (teamCode.trim() ? joinTeamWithCode() : goToCreateTeam())"
          >
            {{ myTeamInfo ? '팀 입장하기' : (teamCode.trim() ? '팀 가입하기' : '팀 만들기') }}
          </el-button>

          <!-- Team Code Input Form -->
          <div class="team-code-form">
            <div class="team-code-input-wrapper">
              <i class="el-icon-lock"></i>
              <input
                v-if="myTeamInfo"
                type="text"
                class="team-code-input"
                :placeholder="myTeamInfo.teamCode"
                readonly
              >
              <input
                v-else
                v-model="teamCode"
                type="text"
                class="team-code-input"
                placeholder="팀 코드를 입력하세요."
                :disabled="!canJoinTeam"
                @keyup.enter="joinTeamWithCode"
              >
            </div>
          </div>
          <p v-if="hasPendingRequest" class="pending-notice" @click="goToPendingApproval">
            <i class="el-icon-warning-outline"></i> 팀 가입 대기 중입니다.
            <i class="el-icon-arrow-right pending-arrow"></i>
          </p>
        </template>
      </div>

      <!-- League Schedule Section -->
      <div
        class="league-section"
        :class="{ 'expanded': isExpanded, 'dragging': isDragging }"
        :style="sectionStyle"
        @touchstart="onDragStart"
        @mousedown="onDragStart"
      >
        <div
          class="league-section-handle"
          @touchstart.prevent="onDragStart"
          @mousedown.prevent="onDragStart"
        >
          <div class="handle-bar"></div>
        </div>
        <div class="league-header">
          <div class="calendar-nav">
          <i class="el-icon-arrow-left" @click="previousMonth"></i>
          <span class="current-month">{{ currentMonth }}</span>
          <i class="el-icon-arrow-right" @click="nextMonth"></i>
        </div>
        </div>

        <!-- Date Selector Row -->
        <div class="date-selector-row">
          <div class="date-item all-btn"
               :class="{ 'selected': showAllMonth }"
               @click="selectAll">
            <div class="day-number">전체</div>
          </div>
          <div class="date-item"
               v-for="day in getDaysInMonth(currentYear, currentMonthIndex)"
               :key="day"
               :class="{ 'selected': !showAllMonth && isSelectedDate(day), 'has-match': hasMatchOnDay(day) }"
               @click="selectDate(day)">
            <div class="day-label">{{ getDayLabel(day) }}</div>
            <div class="day-number">{{ day }}</div>
            <div v-if="hasMatchOnDay(day)" class="match-dot"></div>
          </div>
        </div>

        <div class="league-section-content">

        <!-- Upcoming Match Cards -->
        <div class="match-cards">
          <div v-if="!myTeamInfo" class="no-team-message">
            <p>팀에 소속되면 매치 일정을 확인할 수 있어요!</p>
          </div>
          <div v-else-if="filteredMatches.length === 0" class="no-match-message">
            <p>{{ showAllMonth ? '이번 달 매치 일정이 없습니다.' : '선택한 날짜에 매치 일정이 없습니다.' }}</p>
          </div>
          <div class="guest-list" v-else>
              <div
                v-for="(match, index) in filteredMatches"
                :key="index"
                class="team-card"
                @click="goToMatchDetail(match)"
              >
                <div class="team-card-left">
                  <img :src="match.logo | thumb" :alt="match.name" class="team-logo">
                </div>
                <div class="team-card-right">
                  <div class="team-tags">
                    <span class="tag">{{ match.matchTypeLabel }}</span>
                    <!-- <span class="tag">매너 {{ match.manner }}점</span> -->
                    <span class="tag">{{ match.matchFormatLabel }}</span>
                    <span class="tag match-status-tag" :class="'status-' + match.statusKey">{{ match.statusLabel }}</span>
                  </div>
                  <div class="team-match-info">
                    {{ match.matchDate }} ({{ match.matchDay }}) {{ match.matchTime }}
                  </div>
                  <div class="guest-location-row">
                    <div class="guest-location">
                      <span>{{ match.stadiumName }}</span>
                      <i class="el-icon-arrow-right"></i>
                    </div>
                    <div class="guest-members">
                      <i class="el-icon-user"></i>
                      <span v-if="match.hasGuestRecruitment">{{ match.teamMemberCount + match.guestCurrentMembers }} / {{ match.maxPlayers }}</span>
                      <span v-else>{{ match.teamMemberCount }} / {{ match.maxPlayers }}</span>
                    </div>
                  </div>
                </div>
                <div v-if="match.isCompleted" class="recruitment-overlay">
                  <div class="recruitment-status">경기 종료</div>
                </div>
              </div>
            </div>
        </div>
        </div>
      </div>
    </div>

    <!-- Footer -->
  </div>
</template>

<script lang="ts">
import {
  Vue,
  Component,
  Prop,
  Watch,
} from 'vue-property-decorator';
import VueSlickCarousel from 'vue-slick-carousel';
import 'vue-slick-carousel/dist/vue-slick-carousel.css';
import 'vue-slick-carousel/dist/vue-slick-carousel-theme.css';
import {
  getTeamByCode,
  joinTeam,
  checkMembershipStatus,
  getMyTeams,
  MembershipStatus,
} from '@/api/team';
import { getMyTeamMatches } from '@/api/match';
import { getGuestRecruitmentsByDateRange } from '@/api/guest';
import { fileUrl, THUMB } from '@/utils/fileUrl';
import { isMatchEnded } from '@/utils/matchTime';
import { byNearest } from '@/utils/sortByNearest';

interface MatchCard {
  uid: string
  name: string
  logo: string
  matchTypeLabel: string
  manner: number
  matchFormatLabel: string
  matchDate: string
  matchDay: string
  matchTime: string
  stadiumName: string
  statusLabel: string
  statusKey: string
  isCompleted: boolean
  hasGuestRecruitment: boolean
  guestCurrentMembers: number
  guestMaxMembers: number
  teamMemberCount: number
  maxPlayers: number
  date: Date
}

interface MyTeam {
  uid: string
  name: string
  teamCode: string
  logoUrl?: string
}

interface LeagueTeam {
  name: string
  logo: string
  played: number
  wins: number
  draws: number
  losses: number
  points: number
  goals: number
  conceded: number
  difference: number
}

interface Match {
  uid: string
  date: string
  day: string
  time: string
  location: string
  homeTeam: string
  awayTeam: string
  homeLogo: string
  awayLogo: string
  homeScore?: number
  awayScore?: number
}

type TeamCard = any

@Component({
  components: {
    VueSlickCarousel,
  },
})
export default class extends Vue {
  @Prop({ default: '' }) private selectedRegion!: string

  private isExpanded = false

  private isDragging = false

  private fromHandle = false

  /** 펼친 상태에서 목록 맨 위에서 시작한 끌기 — 아래로 끌면 창을 닫는다 */
  private contentPull = false

  private dragStartY = 0

  private dragStartClientX = 0

  private dragStartTop = 0

  private sectionTop: number | null = null

  private touchMoveIntent: 'unknown' | 'vertical' | 'horizontal' = 'unknown'

  private rafId: number | null = null

  private pendingTop: number | null = null

  private collapsedTop = 280

  private expandedTop = 80

  private currentYear = new Date().getFullYear()

  private currentMonthIndex = new Date().getMonth()

  private touchStartX = 0

  private touchEndX = 0

  private teamCode = ''

  private myTeamInfo: MyTeam | null = null

  private canCreateTeam = true

  private canJoinTeam = true

  private hasPendingRequest = false

  private isLoading = false

  private matchData: MatchCard[] = []

  private selectedDate: Date = new Date()

  private selectedDay: number = new Date().getDate()

  private showAllMonth = true

  private isInitialLoading = true

  get currentMonth(): string {
    return `${this.currentYear}.${String(this.currentMonthIndex + 1).padStart(2, '0')}`;
  }

  get filteredMatches(): MatchCard[] {
    const now = Date.now();
    // 가까운 일정이 위(지난 경기는 그 아래 최근 순) — utils/sortByNearest
    const byProximity = byNearest((m: MatchCard) => m.date.getTime());

    if (this.showAllMonth) {
      return this.matchData
        .filter((m) => m.date.getFullYear() === this.currentYear
          && m.date.getMonth() === this.currentMonthIndex)
        .sort(byProximity);
    }
    return this.matchData
      .filter((m) => this.isSameDate(m.date, this.selectedDate))
      .sort(byProximity);
  }

  private slickOptions = {
    dots: false,
    infinite: true,
    speed: 500,
    slidesToShow: 1,
    slidesToScroll: 1,
    arrows: false,
    centerMode: true,
    centerPadding: '20px',
    swipeToSlide: true,
    touchThreshold: 5,
    initialSlide: 0,
    variableWidth: true,
  }

  private leagueTable: LeagueTeam[] = []

  private recentMatches: Match[] = []

  private upcomingMatches: Match[] = []

  private guestData: any[] = []

  get filteredGuests(): any[] {
    return this.guestData.filter((guest) => this.isSameDate(guest.date, this.selectedDate));
  }

  private isSameDate(date1: Date, date2: Date): boolean {
    return date1.getFullYear() === date2.getFullYear()
      && date1.getMonth() === date2.getMonth()
      && date1.getDate() === date2.getDate();
  }

  get matchDaysSet(): Set<number> {
    const days = new Set<number>();
    this.matchData.forEach((m) => {
      if (m.date.getFullYear() === this.currentYear
        && m.date.getMonth() === this.currentMonthIndex) {
        days.add(m.date.getDate());
      }
    });
    return days;
  }

  private hasMatchOnDay(day: number): boolean {
    return this.matchDaysSet.has(day);
  }

  private getDaysInMonth(year: number, month: number): number[] {
    const daysCount = new Date(year, month + 1, 0).getDate();
    return Array.from({ length: daysCount }, (_, i) => i + 1);
  }

  private getDayLabel(day: number): string {
    const date = new Date(this.currentYear, this.currentMonthIndex, day);
    const days = ['일', '월', '화', '수', '목', '금', '토'];
    return days[date.getDay()];
  }

  private selectAll(): void {
    this.showAllMonth = true;
  }

  private selectDate(day: number): void {
    this.showAllMonth = false;
    this.selectedDay = day;
    this.selectedDate = new Date(this.currentYear, this.currentMonthIndex, day);
  }

  private isSelectedDate(day: number): boolean {
    return day === this.selectedDay
      && this.currentYear === this.selectedDate.getFullYear()
      && this.currentMonthIndex === this.selectedDate.getMonth();
  }

  get sectionStyle(): Record<string, string> {
    if (this.sectionTop !== null) {
      return { top: `${this.sectionTop}px`, transition: this.isDragging ? 'none' : 'top 0.3s ease' };
    }
    return {};
  }

  /** 펼친 창의 빈 곳(창 바깥)을 누르면 닫는다 — 버튼·입력·헤더 아이콘 등 누를 수 있는 곳은 제외(2026-12) */
  private onOutsideTap(e: MouseEvent): void {
    if (!this.isExpanded) return;
    const t = e.target as HTMLElement;
    if (t.closest('.league-section, button, a, input, select, textarea, i, img, svg, .el-select, .el-popover, .el-dialog, .el-message-box, .footer, [role="button"]')) return;
    this.collapseSection();
  }

  private collapseSection(): void {
    this.sectionTop = this.collapsedTop;
    this.isExpanded = false;
  }

  private expandSection(): void {
    this.sectionTop = this.expandedTop;
    this.isExpanded = true;
  }

  private onDragStart(e: TouchEvent | MouseEvent): void {
    const target = e.target as HTMLElement;
    this.fromHandle = !!target.closest('.league-section-handle');
    const fromContent = !!target.closest('.league-section-content');

    // 펼쳐진 상태에서 콘텐츠 영역을 터치한 경우, 패널 드래그 대신
    // 네이티브 스크롤이 동작하도록 드래그를 시작하지 않는다.
    // 목록이 스크롤된 상태면 스크롤에 맡기고, 맨 위에 있으면 '아래로 끌기 = 닫기'로 받는다(2026-12)
    this.contentPull = false;
    if (this.isExpanded && fromContent && !this.fromHandle) {
      const content = target.closest('.league-section-content') as HTMLElement | null;
      if (content && content.scrollTop > 0) return;
      this.contentPull = true;
    }

    this.isDragging = true;
    this.touchMoveIntent = this.fromHandle ? 'vertical' : 'unknown';
    this.dragStartY = 'touches' in e ? e.touches[0].clientY : e.clientY;
    this.dragStartClientX = 'touches' in e ? e.touches[0].clientX : (e as MouseEvent).clientX;
    const el = (e.target as HTMLElement).closest('.league-section') as HTMLElement;
    if (el) {
      this.dragStartTop = el.getBoundingClientRect().top;
    }
    document.addEventListener('touchmove', this.onDragMove, { passive: false });
    document.addEventListener('mousemove', this.onDragMove);
    document.addEventListener('touchend', this.onDragEnd);
    document.addEventListener('mouseup', this.onDragEnd);
  }

  private onDragMove(e: TouchEvent | MouseEvent): void {
    if (!this.isDragging) return;

    const clientY = 'touches' in e ? (e as TouchEvent).touches[0].clientY : (e as MouseEvent).clientY;
    const clientX = 'touches' in e ? (e as TouchEvent).touches[0].clientX : (e as MouseEvent).clientX;
    const deltaY = clientY - this.dragStartY;
    const deltaX = Math.abs(clientX - this.dragStartClientX);

    if (this.touchMoveIntent === 'unknown' && (Math.abs(deltaY) > 5 || deltaX > 5)) {
      this.touchMoveIntent = Math.abs(deltaY) >= deltaX ? 'vertical' : 'horizontal';
    }

    if (this.touchMoveIntent === 'horizontal') {
      this.isDragging = false;
      return;
    }

    if (this.touchMoveIntent !== 'vertical') return;

    // 목록 맨 위에서 위로 끄는 건 스크롤 — 창 끌기를 그만둔다
    if (this.contentPull && deltaY < 0) {
      this.isDragging = false;
      return;
    }

    if (e.cancelable) e.preventDefault();

    let newTop = this.dragStartTop + deltaY;
    newTop = Math.max(this.expandedTop, Math.min(newTop, this.collapsedTop));
    this.pendingTop = newTop;

    if (!this.rafId) {
      this.rafId = requestAnimationFrame(() => {
        if (this.pendingTop !== null) {
          this.sectionTop = this.pendingTop;
        }
        this.rafId = null;
      });
    }
  }

  private onDragEnd(): void {
    const wasDragging = this.isDragging;
    this.isDragging = false;

    if (this.rafId !== null) {
      cancelAnimationFrame(this.rafId);
      this.rafId = null;
    }

    document.removeEventListener('touchmove', this.onDragMove);
    document.removeEventListener('mousemove', this.onDragMove);
    document.removeEventListener('touchend', this.onDragEnd);
    document.removeEventListener('mouseup', this.onDragEnd);

    const intent = this.touchMoveIntent;
    this.touchMoveIntent = 'unknown';

    // 손잡이를 끌지 않고 누르기만 하면 열고 닫기
    // (손가락이 몇 px 흔들리는 건 누른 것으로 본다)
    if (wasDragging && this.fromHandle
      && (this.pendingTop === null || Math.abs(this.pendingTop - this.dragStartTop) < 6)) {
      this.pendingTop = null;
      if (this.isExpanded) this.collapseSection();
      else this.expandSection();
      return;
    }

    if (!wasDragging || intent === 'horizontal' || this.pendingTop === null) {
      this.pendingTop = null;
      return;
    }

    const finalTop = this.pendingTop;
    this.pendingTop = null;

    const mid = (this.collapsedTop + this.expandedTop) / 2;
    if (finalTop < mid) {
      this.sectionTop = this.expandedTop;
      this.isExpanded = true;
    } else {
      this.sectionTop = this.collapsedTop;
      this.isExpanded = false;
    }
  }

  private previousMonth(): void {
    if (this.currentMonthIndex === 0) {
      this.currentMonthIndex = 11;
      this.currentYear -= 1;
    } else {
      this.currentMonthIndex -= 1;
    }
    this.showAllMonth = true;
    this.selectedDay = 1;
    this.selectedDate = new Date(this.currentYear, this.currentMonthIndex, 1);
  }

  private nextMonth(): void {
    if (this.currentMonthIndex === 11) {
      this.currentMonthIndex = 0;
      this.currentYear += 1;
    } else {
      this.currentMonthIndex += 1;
    }
    this.showAllMonth = true;
    this.selectedDay = 1;
    this.selectedDate = new Date(this.currentYear, this.currentMonthIndex, 1);
  }

  private handleTouchStart(event: TouchEvent): void {
    this.touchStartX = event.touches[0].clientX;
  }

  private handleTouchMove(event: TouchEvent): void {
    this.touchEndX = event.touches[0].clientX;
  }

  private handleTouchEnd(): void {
    const difference = this.touchStartX - this.touchEndX;
    if (Math.abs(difference) > 50) {
      // Swipe detected
    }
  }

  private goToMatchDetail(match: any): void {
    this.$router.push({
      path: `/match-detail/${match.uid}`,
      query: { type: 'match' },
    });
  }

  private async joinTeamWithCode(): Promise<void> {
    if (!this.teamCode.trim()) {
      this.$message.warning('팀 코드를 입력해주세요.');
      return;
    }

    if (!this.canJoinTeam) {
      this.$message.warning('이미 소속된 팀이 있거나, 가입 대기 중인 팀이 있습니다.');
      return;
    }

    try {
      const teamResponse = await getTeamByCode(this.teamCode);
      const team = teamResponse.data;

      this.$router.push(`/team-recruit-detail/${team.uid}`);
    } catch (error: any) {
      console.error('Team search failed:', error);
      this.$message.error(error.response?.data?.message || '팀을 찾을 수 없습니다.');
    }
  }

  private goToCreateTeam(): void {
    if (!this.canCreateTeam) {
      this.$message.warning('이미 팀을 생성하였습니다. 1계정 1팀만 생성 가능합니다.');
      return;
    }
    this.$router.push('/create-team');
  }

  private enterMyTeam(): void {
    if (!this.canCreateTeam && this.myTeamInfo) {
      this.$router.push(`/team/${this.myTeamInfo.teamCode}`);
    }
  }

  private goToPendingApproval(): void {
    this.$router.push('/pending-approval');
  }

  /** 창이 펼쳐져 있을 때만 문서 전체 클릭을 듣는다 — 창 위 빈 곳은 레이아웃의 헤더라 이 페이지의 @click이 닿지 않는다(2026-12) */
  @Watch('isExpanded')
  onSectionExpandedChanged(expanded: boolean): void {
    document.removeEventListener('click', this.onOutsideTap);
    if (!expanded) return;
    // 펼친 그 클릭이 곧바로 닫기로 잡히지 않게 다음 틱에 붙인다
    setTimeout(() => {
      if (!this.isExpanded) return;
      document.addEventListener('click', this.onOutsideTap);
      this.$once('hook:beforeDestroy', () => document.removeEventListener('click', this.onOutsideTap));
    }, 0);
  }

  async created() {
    this.currentYear = new Date().getFullYear();
    this.currentMonthIndex = new Date().getMonth();
    this.selectedDay = new Date().getDate();
    this.selectedDate = new Date();

    this.isInitialLoading = true;
    try {
      await Promise.all([
        this.loadGuestData(),
        this.loadMembershipStatus(),
      ]);
      if (this.myTeamInfo) {
        await this.loadTeamMatches();
      }
    } finally {
      this.isInitialLoading = false;
    }
  }

  @Watch('selectedRegion')
  async onRegionChange() {
    await this.loadGuestData();
  }

  @Watch('currentMonthIndex')
  async onMonthChange() {
    if (this.myTeamInfo) {
      await this.loadTeamMatches();
    }
  }

  private async loadMembershipStatus(): Promise<void> {
    try {
      const response = await checkMembershipStatus();
      const status = response.data as MembershipStatus;
      console.log('Membership Status:', status);
      this.canCreateTeam = status.canCreateTeam;
      this.canJoinTeam = status.canJoinTeam;
      this.hasPendingRequest = status.hasPendingRequest;

      const hasCreatedTeam = (status as any).hasCreatedTeam || false;

      // 팀이 있으면 (만들었든 가입했든) 팀 정보 로드
      if (status.hasTeam || hasCreatedTeam) {
        try {
          const teamsResponse = await getMyTeams();
          console.log('My Teams Response:', teamsResponse.data);
          // /api/team/my 는 단일 객체 또는 배열을 반환할 수 있음
          const teamData = teamsResponse.data;
          let team = null;
          if (Array.isArray(teamData)) {
            team = teamData.length > 0 ? teamData[0] : null;
          } else {
            team = teamData;
          }
          if (team && team.uid) {
            this.myTeamInfo = {
              uid: team.uid,
              name: team.name,
              teamCode: team.teamCode,
              logoUrl: team.logoUrl || team.logoFileUid,
            };
            console.log('Set myTeamInfo:', this.myTeamInfo);
          }
        } catch (error) {
          console.warn('Failed to load team info:', error);
        }
      }
    } catch (error) {
      console.warn('Membership status check failed:', error);
    }
  }

  private async loadTeamMatches(): Promise<void> {
    if (!this.myTeamInfo) return;

    this.isLoading = true;
    try {
      const response = await getMyTeamMatches(this.myTeamInfo.uid);
      const matches = response.data?.content || response.data || [];
      const dayNames = ['일', '월', '화', '수', '목', '금', '토'];

      this.matchData = matches.map((match: any) => {
        const matchDate = new Date(match.matchDate);
        // 시간 정보가 있으면 date 객체에 반영 (시간순 정렬용)
        if (match.matchTime) {
          const timeStr = String(match.matchTime);
          const timeParts = timeStr.split(':');
          if (timeParts.length >= 2) {
            matchDate.setHours(parseInt(timeParts[0], 10) || 0);
            matchDate.setMinutes(parseInt(timeParts[1], 10) || 0);
          }
        }
        // 운영진이 종료를 누르기 전이라도 경기 끝 시각(시작 + 소요 시간)이 지나면 종료로 보인다(2026-12-11)
        const isEnded = match.status === 'COMPLETED'
          || (match.status !== 'CANCELLED' && isMatchEnded(match.matchDate, match.matchTime, match.durationHours));
        const isCompleted = isEnded || match.status === 'CANCELLED';

        return {
          uid: match.uid,
          name: match.hostTeamName || this.myTeamInfo!.name,
          logo: (() => {
            const raw = match.hostTeamLogoUrl;
            if (!raw) return this.getTeamLogo(match.hostTeamName || this.myTeamInfo!.name);
            return fileUrl(raw, THUMB.SMALL);
          })(),
          matchTypeLabel: this.formatMatchType(match.matchType),
          manner: match.hostTeamMannerScore || 0,
          matchFormatLabel: this.formatMatchFormat(match.matchFormat),
          matchDate: `${String(matchDate.getMonth() + 1).padStart(2, '0')}월 ${String(matchDate.getDate()).padStart(2, '0')}일`,
          matchDay: dayNames[matchDate.getDay()],
          matchTime: this.formatTime(match.matchTime),
          stadiumName: match.stadiumName || '',
          statusLabel: isEnded ? '경기종료' : this.formatStatus(match.status),
          statusKey: isEnded ? 'completed' : (match.status || '').toLowerCase(),
          isCompleted,
          hasGuestRecruitment: match.hasGuestRecruitment || false,
          guestCurrentMembers: match.guestCurrentMembers || 0,
          guestMaxMembers: match.guestMaxMembers || 0,
          teamMemberCount: match.teamMemberCount || 0,
          maxPlayers: match.maxPlayers || 0,
          date: matchDate,
        };
      });
    } catch (error) {
      console.error('Failed to load team matches:', error);
      this.matchData = [];
    } finally {
      this.isLoading = false;
    }
  }

  private getTeamLogo(teamName: string): string {
    if (!teamName) return 'https://ui-avatars.com/api/?name=?&background=061da1&color=fff&size=60';
    const initials = teamName.slice(0, 2);
    return `https://ui-avatars.com/api/?name=${encodeURIComponent(initials)}&background=061da1&color=fff&size=60`;
  }

  private formatMatchType(type: string): string {
    const typeMap: Record<string, string> = {
      FRIENDLY: '친선 경기',
      FREE: '자체 경기',
    };
    return typeMap[type] || type || '';
  }

  private formatMatchFormat(format: string): string {
    const formatMap: Record<string, string> = {
      FOUR_VS_FOUR: '4 대 4',
      FIVE_VS_FIVE: '5 대 5',
      SIX_VS_SIX: '6 대 6',
      SEVEN_VS_SEVEN: '7 대 7',
    };
    return formatMap[format] || format || '';
  }

  private formatStatus(status: string): string {
    const statusMap: Record<string, string> = {
      RECRUITING: '모집중',
      MATCHED: '매칭완료',
      IN_PROGRESS: '진행중',
      COMPLETED: '경기종료',
      CANCELLED: '취소됨',
    };
    return statusMap[status] || status || '';
  }

  private formatTime(time: string): string {
    if (!time) return '';
    const parts = time.split(':');
    if (parts.length < 2) return time;
    const hour = parseInt(parts[0], 10);
    const minute = parts[1];
    const period = hour < 12 ? 'Am' : 'Pm';
    const displayHour = hour > 12 ? hour - 12 : hour;
    return `${period} ${String(displayHour).padStart(2, '0')}:${minute}`;
  }

  private async loadGuestData(): Promise<void> {
    try {
      const today = new Date();
      const startDate = today.toISOString().split('T')[0];
      const endDate = new Date(today.getTime() + 30 * 24 * 60 * 60 * 1000).toISOString().split('T')[0];

      const regionParams: any = {};
      if (this.selectedRegion) {
        regionParams.regionSido = '경남';
        regionParams.regionSigungu = this.selectedRegion;
      }

      const response = await getGuestRecruitmentsByDateRange(startDate, endDate, regionParams);
      if (response.data) {
        const guests = response.data.content || response.data || [];
        const dayNames = ['일', '월', '화', '수', '목', '금', '토'];

        this.guestData = guests.map((guest: any) => {
          const matchDate = new Date(guest.matchDate);
          const isFull = guest.currentGuests >= guest.maxGuests;

          return {
            uid: guest.uid,
            name: guest.teamName,
            logo: guest.teamLogoUrl || `https://ui-avatars.com/api/?name=${encodeURIComponent(guest.teamName?.substring(0, 2) || 'T')}&background=random&color=fff&size=60`,
            league: '',
            manner: guest.teamMannerScore || 0,
            matchType: guest.matchType === 'FRIENDLY' ? '친선 경기' : '자체 경기',
            teamSize: this.formatMatchFormat(guest.matchFormat),
            matchDate: `${String(matchDate.getMonth() + 1).padStart(2, '0')}월 ${String(matchDate.getDate()).padStart(2, '0')}일`,
            matchDay: dayNames[matchDate.getDay()],
            matchTime: guest.matchTime,
            location: guest.stadiumName,
            date: matchDate,
            teamLogo: guest.teamLogoUrl,
            currentMembers: guest.currentGuests,
            maxMembers: guest.maxGuests,
            isRecruitmentClosed: isFull,
          };
        });
      }
    } catch (error) {
      console.error('Failed to load guest data:', error);
    }
  }
}
</script>

<style scoped>
/* Styles moved to style.css - Home Page Specific Styles section */
.league-header{
  margin-bottom:0px;
}

.league-page .league-section {
  padding-top: 30px !important;
  overflow: hidden !important;
  will-change: top;
}

.league-page .league-section .league-section-handle {
  touch-action: none;
}

/* Loading State */
.team-section .loading-container {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 200px;
  padding: 40px 20px;
}

.team-section .loading-icon {
  font-size: 36px;
  color: #409eff;
  margin-bottom: 12px;
}

.team-section .loading-text {
  font-size: 17px;
  color: #606266;
  margin: 0;
}

.my-team-card {
  display: flex;
  align-items: center;
  gap: 16px;
  background: #fff;
  border-radius: 12px;
  padding: 16px;
  margin-bottom: 15px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);
}

.my-team-logo {
  width: 60px;
  height: 60px;
  border-radius: 50%;
  object-fit: cover;
}

.my-team-info {
  flex: 1;
}

.my-team-name {
  font-size: 20px;
  font-weight: bold;
  color: #333;
  margin-bottom: 4px;
}

.my-team-code {
  font-size: 16px;
  color: #999;
}

.pending-notice {
  padding:0 30px;
  font-size: 16px;
  color: #e6a23c;
  margin-top: 8px;
  display: flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  transition: opacity 0.15s;
}

.pending-notice:active {
  opacity: 0.7;
}

.pending-arrow {
  margin-left: auto;
  font-size: 17px;
  color: #ccc;
}

.no-team-message,
.no-match-message {
  text-align: center;
  padding: 40px 20px;
  color: #999;
  font-size: 17px;
}

.match-status-tag {
  font-weight: 600;
}

.match-status-tag.status-recruiting {
  color: #409eff;
  background: rgba(64, 158, 255, 0.1);
  border-color: rgba(64, 158, 255, 0.3);
}

.match-status-tag.status-matched {
  color: #67c23a;
  background: rgba(103, 194, 58, 0.1);
  border-color: rgba(103, 194, 58, 0.3);
}

.match-status-tag.status-completed {
  color: #909399;
}

.match-status-tag.status-cancelled {
  color: #f56c6c;
}

/* All button in date selector */
.date-item.all-btn {
  min-width: 60px;
  flex-shrink: 0;
  align-items: center;
  left: 0;
  z-index: 2;
  background: #f5f5f5;
}

.date-item.all-btn .day-number {
  font-size: 18px;
  font-weight: 700;
}

.date-item.all-btn.selected {
  background: #061da1;
}

.date-item.all-btn.selected .day-number {
  color: #fff;
}

/* Match dot indicator on calendar dates */
.date-item {
  position: relative;
}

.match-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #061da1;
  margin: 2px auto 0;
}

.date-item.selected .match-dot {
  background: #fff;
}

.date-item.has-match .day-number {
  font-weight: 700;
}

.team-enter-button {
  background-color: #f7c600 !important;
  border-color: #f7c600 !important;
  color: #ffffff !important;
}

.team-enter-button:hover {
  background-color: #e0b400 !important;
  border-color: #e0b400 !important;
}
</style>
