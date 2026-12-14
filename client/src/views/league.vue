<template>
  <div class="main league-page">
    <div class="background-wave"></div>
    <!-- Content -->
    <div class="content">
      <!-- Team Cards Section -->
      <div v-show="currentView === 'main'" class="team-section">
        <h2 class="section-title">뛰장 리그를 소개합니다!</h2>
        <div v-if="isLoading && banners.length === 0" class="loading-container">
          <i class="el-icon-loading"></i> 로딩 중...
        </div>
        <VueSlickCarousel
          v-else-if="banners.length > 0"
          v-bind="slickOptions"
          class="team-cards-container banner-carousel"
        >
          <div
            v-for="banner in banners"
            :key="banner.uid"
            class="banner-card"
            @click="handleBannerClick(banner)"
          >
            <img :src="banner.imageUrl" :alt="banner.title" class="banner-image">
          </div>
        </VueSlickCarousel>
        <div v-else class="empty-message">
          등록된 배너가 없습니다.
        </div>
      </div>

      <!-- League Schedule Section -->
      <div
        class="league-section"
        :class="{ 'expanded': currentView !== 'main' || isExpanded, 'dragging': isDragging }"
        :style="currentView === 'main' ? sectionStyle : {}"
        @touchstart="onDragStart"
        @mousedown="onDragStart"
      >
        <!-- Back Button (서브뷰일 때) -->
        <div v-if="currentView !== 'main'" class="league-back-header">
          <button class="league-back-btn" @click="goBack">
            <i class="el-icon-arrow-left"></i>
            <span>돌아가기</span>
          </button>
        </div>
        <div
          v-if="currentView === 'main'"
          class="league-section-handle"
          @touchstart.prevent="onDragStart"
          @mousedown.prevent="onDragStart"
        >
          <div class="handle-bar"></div>
        </div>
        <div class="league-section-content" :class="{ 'sub-view-content': currentView !== 'main' }">
          <!-- 메인 뷰 -->
          <template v-if="currentView === 'main'">
            <div class="league-join-team">
              <div class="join-team-header">
                <h3 class="join-team-title">리그 참가 팀</h3>
                <button class="add-team-button" @click="$router.push('/league-teams')">
                  <i class="el-icon-circle-plus-outline"></i>
                </button>
              </div>
              <div v-if="isLoading" class="loading-container">
                <i class="el-icon-loading"></i> 로딩 중...
              </div>
              <VueSlickCarousel
                v-else-if="leagueParticipatingTeams.length > 0"
                v-bind="joinTeamSlickOptions"
                class="join-team-carousel"
              >
                <div
                  v-for="(team, index) in leagueParticipatingTeams"
                  :key="index"
                  class="join-team-card"
                  @click="navigateToTeam(team.teamCode)"
                >
                  <div class="team-badge-wrapper">
                    <span class="team-league-badge" :style="{ background: team.leagueColor }">{{ team.leagueName }}</span>
                    <div class="team-logo-container">
                      <img :src="team.logo | thumb" :alt="team.name" class="join-team-logo">
                    </div>
                  </div>
                  <div class="join-team-name">{{ team.name }}</div>
                </div>
              </VueSlickCarousel>
              <div v-else class="empty-message">
                참가 팀이 없습니다.
              </div>
            </div>
            <div class="league-join-team">
              <div class="join-team-header">
                <h3 class="join-team-title">팀 회원 모집</h3>
                <button class="add-team-button" @click="$router.push('/team-recruit')">
                  <i class="el-icon-circle-plus-outline"></i>
                </button>
              </div>
              <div v-if="isLoading" class="loading-container">
                <i class="el-icon-loading"></i> 로딩 중...
              </div>
              <VueSlickCarousel
                v-else-if="recruitingTeams.length > 0"
                v-bind="joinTeamSlickOptions"
                class="join-team-carousel"
              >
                <div
                  v-for="(team, index) in recruitingTeams"
                  :key="index"
                  class="join-team-card"
                  @click="$router.push(`/team-recruit-detail/${team.teamUid}`)"
                >
                  <div class="team-badge-wrapper">
                    <!-- <span class="team-league-badge" :style="{ background: team.leagueColor }">{{ team.leagueName }}</span> -->
                    <div class="team-logo-container">
                      <img :src="team.logo | thumb" :alt="team.name" class="join-team-logo">
                    </div>
                  </div>
                  <div class="join-team-name">{{ team.name }}</div>
                </div>
              </VueSlickCarousel>
              <div v-else class="empty-message">
                모집 중인 팀이 없습니다.
              </div>
            </div>

            <div class="match-cards">
              <div class="league-action-buttons">
                <button class="league-action-btn" @click="showView('schedule')">
                  <i class="el-icon-date"></i>
                  <span>리그 일정</span>
                </button>
                <button class="league-action-btn" @click="showView('status')">
                  <i class="el-icon-s-data"></i>
                  <span>리그 현황</span>
                </button>
              </div>
            </div>
          </template>

          <!-- 리그 일정 뷰 -->
          <LeagueScheduleView
            v-if="currentView === 'schedule'"
            :selected-region="selectedRegion"
            @navigate="showView"
          />

          <!-- 리그 현황 뷰 -->
          <LeagueStatusView
            v-if="currentView === 'status'"
            :selected-region="selectedRegion"
          />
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
  getLeagueList, getLeagueTeams, LeagueTeamResponse,
} from '@/api/league';
import { getActiveBanners } from '@/api/banner';
import { getRecruitingTeams } from '@/api/team';
import LeagueScheduleView from '@/components/league/LeagueScheduleView.vue';
import LeagueStatusView from '@/components/league/LeagueStatusView.vue';
import { fileUrl, THUMB } from '@/utils/fileUrl';

interface Banner {
  uid: string
  title: string
  imageUrl: string
  linkUrl?: string
  leagueUid?: string
  displayOrder: number
  targetPage: string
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

interface JoinTeam {
  teamUid: string
  teamCode: string
  name: string
  logo: string
  leagueName: string
  leagueColor: string
}

@Component({
  components: {
    VueSlickCarousel,
    LeagueScheduleView,
    LeagueStatusView,
  },
})
export default class extends Vue {
  @Prop({ default: '' }) private selectedRegion!: string

  private selectedLeague = 'a-league'

  private currentView: 'main' | 'schedule' | 'status' = 'main'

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

  private collapsedTop = 290

  private expandedTop = 80

  private currentYear = 2025

  private currentMonthIndex = 0

  private touchStartX = 0

  private touchEndX = 0

  private isLoading = false

  private banners: Banner[] = []

  private leagueParticipatingTeams: JoinTeam[] = []

  private recruitingTeams: JoinTeam[] = []

  get currentMonth(): string {
    return `${this.currentYear}년 ${this.currentMonthIndex + 1}월`;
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
    await this.loadData();
    this.$root.$on('league:reset-view', this.resetToMain);
  }

  beforeDestroy() {
    this.$root.$off('league:reset-view', this.resetToMain);
  }

  private resetToMain() {
    this.currentView = 'main';
  }

  @Watch('selectedRegion')
  async onRegionChange() {
    await this.loadData();
  }

  private async loadData(): Promise<void> {
    this.isLoading = true;
    try {
      // 0. 배너 조회 (API 연동, 선택된 지역 시/군/구 코드 적용)
      try {
        const bannerParams: { targetPage: 'LEAGUE', regionSigungu?: string } = {
          targetPage: 'LEAGUE',
        };
        if (this.selectedRegion) {
          bannerParams.regionSigungu = this.selectedRegion;
        }
        const bannerRes = await getActiveBanners(bannerParams);
        this.banners = bannerRes.data?.content || bannerRes.data || [];
      } catch {
        this.banners = [];
      }

      // 1. 리그 목록 조회 (RECRUITING + IN_PROGRESS 모두 포함)
      const leagueBaseParams: any = { page: 0, size: 10 };
      if (this.selectedRegion) {
        leagueBaseParams.regionCode = this.selectedRegion;
      }

      const [inProgressRes, recruitingRes] = await Promise.all([
        getLeagueList({ ...leagueBaseParams, status: 'IN_PROGRESS' }),
        getLeagueList({ ...leagueBaseParams, status: 'RECRUITING' }),
      ]);
      const leagues = [
        ...(inProgressRes.data?.content || []),
        ...(recruitingRes.data?.content || []),
      ];

      if (leagues.length > 0) {
        // 모든 조회된 리그의 참가 팀 합산 (Promise.all 사용)
        const teamPromises: Promise<JoinTeam[]>[] = leagues.map((league: any) => getLeagueTeams(league.uid)
          .then((leagueTeamsResponse): JoinTeam[] => {
            const leagueTeamsData: LeagueTeamResponse[] = leagueTeamsResponse.data || [];
            return leagueTeamsData.map((team: LeagueTeamResponse): JoinTeam => ({
              teamUid: team.teamUid,
              teamCode: team.teamCode || team.teamUid,
              name: team.teamName,
              logo: this.resolveLogoUrl(team.teamLogoUrl, team.teamName),
              leagueName: team.leagueName || 'B리그',
              leagueColor: '#ff8800',
            }));
          })
          .catch((err): JoinTeam[] => {
            console.warn(`Failed to load teams for league ${league.uid}:`, err);
            return [];
          }));

        const allTeamsArrays: JoinTeam[][] = await Promise.all(teamPromises);
        this.leagueParticipatingTeams = allTeamsArrays.reduce(
          (acc: JoinTeam[], teams: JoinTeam[]): JoinTeam[] => acc.concat(teams),
          [],
        );
      } else {
        this.leagueParticipatingTeams = [];
      }

      // 3. 회원 모집 중인 팀 목록 조회 (지역 필터 적용)
      const recruitParams: any = {
        page: 0,
        size: 10,
      };
      if (this.selectedRegion) {
        recruitParams.regionCode = this.selectedRegion;
      }
      const recruitingTeamsResponse = await getRecruitingTeams(recruitParams);
      const recruitData = recruitingTeamsResponse.data || recruitingTeamsResponse;
      const recruitList = recruitData.content || [];

      this.recruitingTeams = recruitList
        .slice(0, 10)
        .map((team: any) => ({
          teamUid: team.teamUid || team.uid,
          name: team.name || team.teamName,
          logo: this.resolveLogoUrl(team.logoUrl || team.teamPhotoUrl, team.name || team.teamName || ''),
          leagueName: team.leagueName || 'B리그',
          leagueColor: team.leagueColor || '#ff8800',
        }));
    } catch (error) {
      console.error('Failed to load data:', error);
      this.$message.error('데이터를 불러오는데 실패했습니다.');
    } finally {
      this.isLoading = false;
    }
  }

  get slickOptions() {
    return {
      dots: true,
      infinite: this.banners.length > 1,
      speed: 500,
      slidesToShow: 1,
      slidesToScroll: 1,
      arrows: false,
      centerMode: true,
      centerPadding: '24px',
      swipeToSlide: true,
      touchThreshold: 5,
      initialSlide: 0,
      variableWidth: false,
      autoplay: this.banners.length > 1,
      autoplaySpeed: 3000,
      draggable: true,
      swipe: true,
    };
  }

  private joinTeamSlickOptions = {
    dots: false,
    infinite: false,
    speed: 500,
    slidesToShow: 3.5,
    slidesToScroll: 1,
    arrows: false,
    swipeToSlide: true,
    touchThreshold: 5,
    variableWidth: false,
    responsive: [
      {
        breakpoint: 480,
        settings: {
          slidesToShow: 3,
        },
      },
      {
        breakpoint: 380,
        settings: {
          slidesToShow: 2.5,
        },
      },
    ],
  }

  private joinTeams: JoinTeam[] = []

  private leagueTable: LeagueTeam[] = []

  private showView(view: 'schedule' | 'status'): void {
    this.currentView = view;
  }

  private goBack(): void {
    this.currentView = 'main';
  }

  private toggleLeagueStatus(): void {
    this.$router.push('/league-status');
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

  private toggleLeagueSection(): void {
    if (this.isExpanded) {
      this.sectionTop = this.collapsedTop;
      this.isExpanded = false;
    } else {
      this.sectionTop = this.expandedTop;
      this.isExpanded = true;
    }
  }

  private goToSchedule(): void {
    this.$router.push('/league-schedule');
  }

  private previousMonth(): void {
    if (this.currentMonthIndex === 0) {
      this.currentMonthIndex = 11;
      this.currentYear -= 1;
    } else {
      this.currentMonthIndex -= 1;
    }
  }

  private nextMonth(): void {
    if (this.currentMonthIndex === 11) {
      this.currentMonthIndex = 0;
      this.currentYear += 1;
    } else {
      this.currentMonthIndex += 1;
    }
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

  private navigateToTeam(teamCode: string): void {
    this.$router.push(`/team/${teamCode}`);
  }

  private async resolveRegionName(): Promise<string> {
    // 간단하게 localStorage나 API에서 가져온 지역명 사용
    // 실제로는 RegionCodeService처럼 코드 → 이름 변환 필요
    return '진주시'; // 임시
  }

  private resolveLogoUrl(raw: string | null | undefined, name: string): string {
    if (!raw) {
      return `https://ui-avatars.com/api/?name=${encodeURIComponent((name || '??').substring(0, 2))}&background=061da1&color=fff&size=80`;
    }
    return fileUrl(raw, THUMB.SMALL);
  }

  private handleBannerClick(banner: Banner): void {
    if (banner.leagueUid) {
      this.$router.push(`/league-detail/${banner.leagueUid}`);
    } else if (banner.linkUrl) {
      if (banner.linkUrl.startsWith('http')) {
        window.open(banner.linkUrl, '_blank');
      } else {
        this.$router.push(banner.linkUrl);
      }
    }
  }
}
</script>

<style scoped>
.league-page .league-section {
  padding-top: 30px !important;
  overflow: hidden !important;
  transition: top 0.4s ease-in-out;
  will-change: top;
}

.league-page .league-section .league-section-handle {
  touch-action: none;
}

.league-page .league-section.expanded {
  /* 70px이면 손잡이가 헤더(73px)에 가려 다시 눌러 닫을 수 없었다 — 다른 화면과 같은 80px(2026-12) */
  top: 80px !important;
  padding-top: 0 !important;
}

/* 뒤로가기 헤더 */
.league-back-header {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  padding: 16px 20px 8px;
}

.league-back-btn {
  display: flex;
  align-items: center;
  gap: 4px;
  background: none;
  border: 1px solid #ddd;
  border-radius: 20px;
  padding: 6px 16px;
  font-size: 16px;
  font-weight: 600;
  color: #333;
  cursor: pointer;
  transition: all 0.2s ease;
}

.league-back-btn:hover {
  background: #f5f5f5;
  border-color: #bbb;
}

.league-back-btn i {
  font-size: 17px;
  font-weight: bold;
}

/* 서브뷰 콘텐츠 스크롤 */
.sub-view-content {
  overflow-y: auto !important;
  -webkit-overflow-scrolling: touch;
}

.loading-container {
  text-align: center;
  padding: 40px;
  color: #999;
  font-size: 17px;
}

.loading-container i {
  font-size: 26px;
  margin-bottom: 10px;
}

.empty-message {
  text-align: center;
  padding: 40px;
  color: #999;
  font-size: 17px;
}

.join-team-card {
  cursor: pointer;
  transition: transform 0.2s;
}

.join-team-card:hover {
  transform: scale(1.05);
}

.match-vs {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.match-vs .team-logo {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  object-fit: cover;
}

.vs-badge {
  font-size: 15px;
  font-weight: 700;
  color: #ff6600;
  background: rgba(255, 102, 0, 0.1);
  padding: 1px 6px;
  border-radius: 4px;
}

.match-teams-names {
  font-size: 16px;
  font-weight: 600;
  color: #333;
  margin-bottom: 4px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 배너 스타일 */
.banner-carousel {
  margin-bottom: 20px;
}

.banner-card {
  cursor: pointer;
  border-radius: 12px;
  overflow: hidden;
  background: #fff;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.08);
  transition: transform 0.2s ease;
}

.banner-card:hover {
  transform: scale(1.02);
}

.banner-image {
  width: 100%;
  height: auto;
  max-height: 120px;
  object-fit: cover;
  display: block;
}

.banner-title {
  padding: 12px 16px;
  font-size: 17px;
  font-weight: 600;
  color: #333;
  text-align: center;
  background: rgba(255, 255, 255, 0.95);
}
</style>
