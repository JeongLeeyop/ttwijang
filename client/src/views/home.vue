<template>
  <div class="main league-page">
    <div class="background-wave"></div>
    <!-- Content -->
    <div class="content">
      <!-- Team Cards Section -->
      <div class="team-section">
        <h2 class="section-title">이 팀이랑 경기 어떠세요?</h2>
        <div v-if="isLoading && teamCards.length === 0" class="loading-container">
          <i class="el-icon-loading"></i> 로딩 중...
        </div>
        <VueSlickCarousel
          v-else-if="teamCards.length > 0"
          v-bind="slickOptions"
          class="team-cards-container"
        >
          <div
            v-for="(card, index) in teamCards"
            :key="index"
            class="team-card"
            @click="navigateToCardDetail(card)"
          >
            <div class="team-card-left">
              <div class="match-vs">
                <img :src="card.teamLogo | thumb" :alt="card.teamName" class="team-logo">
              </div>
            </div>
            <div class="team-card-right">
              <div class="team-tags">
                <span class="tag" :class="card.cardType === 'MATCH' ? 'tag-match' : 'tag-guest'">{{ card.cardType === 'MATCH' ? '매치' : '게스트' }}</span>
                <span v-if="card.matchFormat" class="tag">{{ formatMatchFormat(card.matchFormat) }}</span>
                <span v-if="card.positionType" class="tag">{{ card.positionLabel }}</span>
              </div>
              <!-- <div class="match-teams-names">
                {{ card.teamName }}
              </div> -->
              <div class="team-match-info">
                {{ card.matchDate }} ({{ card.matchDay }}) {{ card.matchTime }}
              </div>
              <div class="team-location">
                {{ card.stadiumName }} <i class="el-icon-arrow-right"></i>
              </div>
            </div>
          </div>
        </VueSlickCarousel>
        <div v-else class="empty-message">
          모집 중인 매치가 없습니다.
        </div>
      </div>

      <!-- Recruiting Teams Section -->
      <!-- <div v-if="recruitingTeams.length > 0" class="recruit-section">
        <div class="recruit-section-header">
          <h2 class="section-title">팀 회원 모집</h2>
          <button class="see-all-btn" @click="$router.push('/team-recruit')">전체보기</button>
        </div>
        <div class="recruit-cards-scroll">
          <div
            v-for="rt in recruitingTeams"
            :key="rt.uid"
             class="recruit-mini-card"
            @click="$router.push(`/team-recruit-detail/${rt.uid}`)"
          >
            <div class="recruit-mini-logo">
              <img
                v-if="rt.logoUrl"
                :src="rt.logoUrl | thumb"
                alt="로고"
                class="mini-logo-img"
              >
              <i v-else class="el-icon-football mini-logo-icon"></i>
            </div>
            <span class="recruit-mini-name">{{ rt.name }}</span>
            <span class="recruit-mini-region">{{ rt.region || '' }}</span>
          </div>
        </div>
      </div> -->

      <!-- League Schedule Section -->
      <!-- touchstart.stop: 앱(Flutter)이 주입한 당겨서 새로고침 스크립트는 document의 touchstart로 제스처를 시작한다.
           패널을 손을 뗐다가 다시 아래로 끌면 그 스크립트가 '당김'으로 판정해 새로고침되므로 여기서 전파를 막는다.
           (패널 드래그 자체는 onDragStart가 document에 touchmove/touchend를 따로 붙여서 영향 없음) -->
      <div
        class="league-section"
        :class="{ 'expanded': isExpanded, 'dragging': isDragging }"
        :style="sectionStyle"
        @touchstart.stop="onDragStart"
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
          <div class="league-title-row">
            <el-select v-model="selectedLeague" :popper-append-to-body="false" placeholder="리그 선택" size="small" class="league-select">
              <el-option
                v-for="league in availableLeagues"
                :key="league.uid"
                :label="league.name"
                :value="league.uid"
              ></el-option>
            </el-select>
            <span class="league-title-text">경기 일정</span>
          </div>
          <div class="league-button-row">
            <button class="status-button" @click="toggleLeagueStatus">현황보기</button>
          </div>
        </div>
        <div class="league-section-content">

        <!-- League Status Expanded View -->
        <div v-if="showLeagueStatus" class="league-status-expanded">
          <h3 class="status-title">리그 현황</h3>
          <!-- Calendar Navigation -->
          <div class="calendar-nav">
            <i class="el-icon-arrow-left" @click="previousMonth"></i>
            <span class="current-month">{{ currentMonth }}</span>
            <i class="el-icon-arrow-right" @click="nextMonth"></i>
          </div>

          <!-- League Table -->
          <div class="league-table">
            <table>
              <thead>
                <tr>
                  <th>경기</th>
                  <th>승점</th>
                  <th>승</th>
                  <th>무</th>
                  <th>패</th>
                  <th>득</th>
                  <th>실</th>
                  <th>차</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(team, index) in leagueTable" :key="index">
                  <td class="rank-cell">
                    <span class="rank-number">{{ index + 1 }}</span>
                    <img :src="team.logo | thumb" :alt="team.name" class="team-mini-logo">
                    <span class="team-name">{{ team.name }}</span>
                  </td>
                  <td class="points">{{ team.points }}</td>
                  <td>{{ team.wins }}</td>
                  <td>{{ team.draws }}</td>
                  <td>{{ team.losses }}</td>
                  <td>{{ team.goals }}</td>
                  <td>{{ team.conceded }}</td>
                  <td>{{ team.difference }}</td>
                </tr>
              </tbody>
            </table>
          </div>

          <!-- Past Match Results -->
          <div class="past-matches">
            <div v-for="(match, index) in recentMatches" :key="index" class="past-match-card" @click="navigateToMatchDetail(match)">
              <div class="past-match-date">{{ match.date }} ({{ match.day }}) {{ match.time }}</div>
              <div class="past-match-teams">
                <div class="past-team">
                  <span class="past-team-name">{{ match.homeTeam }}</span>
                  <img :src="match.homeLogo | thumb" :alt="match.homeTeam" class="past-team-logo">
                </div>
                <div class="past-match-score">
                  <span class="score-number">{{ match.homeScore }}</span>
                  <span class="score-divider">-</span>
                  <span class="score-number">{{ match.awayScore }}</span>
                </div>
                <div class="past-team">
                  <img :src="match.awayLogo | thumb" :alt="match.awayTeam" class="past-team-logo">
                  <span class="past-team-name">{{ match.awayTeam }}</span>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- Upcoming Match Cards -->
        <div v-if="!showLeagueStatus" class="match-cards">
          <div v-if="upcomingMatches.length === 0" class="league-empty-message">
            예정된 경기 일정이 없습니다.
          </div>
          <div
            v-for="(match, index) in upcomingMatches"
            :key="index"
            class="match-card"
            @click="navigateToMatchDetail(match)"
          >
            <i class="el-icon-arrow-right match-arrow"></i>
            <div class="match-date-time">{{ match.date }} ({{ match.day }}) {{ match.time }}</div>
            <div class="match-location">{{ match.location }}</div>
            <div class="match-versus">
              <div class="match-team">
                <span class="match-team-name">{{ match.homeTeam }}</span>
                <img :src="match.homeLogo | thumb" :alt="match.homeTeam" class="match-team-logo">
              </div>
              <span class="vs-text">VS</span>
              <div class="match-team">
                <img :src="match.awayLogo | thumb" :alt="match.awayTeam" class="match-team-logo">
                <span class="match-team-name">{{ match.awayTeam }}</span>
              </div>
            </div>
          </div>
        </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
import { hhmm } from '@/utils/time';
import {
  Vue, Component, Watch, Prop,
} from 'vue-property-decorator';
import VueSlickCarousel from 'vue-slick-carousel';
import 'vue-slick-carousel/dist/vue-slick-carousel.css';
import 'vue-slick-carousel/dist/vue-slick-carousel-theme.css';
import { getLeagueList, getLeagueStandings, getLeagueSchedule } from '@/api/league';
import { getMyTeamMatches } from '@/api/match';
import { isMatchEnded } from '@/utils/matchTime';
import { getGuestRecruitmentList } from '@/api/guest';
import { getRecruitingTeams, getMyTeams } from '@/api/team';
import { storageKey } from '@/enums/localStorage';
import { fileUrl, THUMB } from '@/utils/fileUrl';
import { byNearest, matchTimestamp } from '@/utils/sortByNearest';

interface HomeCard {
  uid: string
  cardType: 'MATCH' | 'GUEST'
  teamName: string
  teamLogo: string
  matchDate: string
  matchDay: string
  matchTime: string
  matchDateRaw: string
  matchTimeRaw: string
  stadiumName: string
  matchFormat?: string
  fee?: number
  positionType?: string
  positionLabel?: string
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

@Component({
  components: {
    VueSlickCarousel,
  },
})
export default class extends Vue {
  @Prop({ default: '' }) private selectedRegion!: string

  private selectedLeague = ''

  private availableLeagues: { uid: string, name: string }[] = []

  private showLeagueStatus = false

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

  private currentYear = new Date().getFullYear()

  private currentMonthIndex = new Date().getMonth()

  private touchStartX = 0

  private touchEndX = 0

  private isLoading = false

  private teamCards: HomeCard[] = []

  private recruitingTeams: any[] = []

  get currentMonth(): string {
    return `${this.currentYear}년 ${this.currentMonthIndex + 1}월`;
  }

  get slickOptions() {
    return {
      dots: true,
      // infinite: this.teamCards.length > 1,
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
      autoplay: this.teamCards.length > 1,
      autoplaySpeed: 3000,
      draggable: true,
      swipe: true,
    };
  }

  private leagueTable: LeagueTeam[] = []

  private recentMatches: Match[] = []

  private upcomingMatches: Match[] = []

  get effectiveRegion(): string {
    return this.selectedRegion || localStorage.getItem(storageKey.selectedRegion) || '';
  }

  @Watch('selectedRegion', { immediate: true })
  async onRegionChange() {
    await this.loadHomeData();
  }

  @Watch('selectedLeague')
  async onLeagueChange() {
    if (this.selectedLeague) {
      await this.loadLeagueData();
    }
  }

  @Watch('currentMonthIndex')
  async onMonthChange() {
    if (this.selectedLeague) {
      await this.loadScheduleOnly();
    }
  }

  private async loadHomeData(): Promise<void> {
    this.isLoading = true;
    try {
      // 리그 목록 로드 (지역 필터 적용, 가입한 팀/리그 여부와 무관하게 전체 상태 조회)
      const leagueParams: any = {};
      if (this.effectiveRegion) {
        leagueParams.regionCode = this.effectiveRegion;
      }

      const leaguesResponse = await getLeagueList(leagueParams);
      console.log('[HOME] 리그 목록 응답:', leaguesResponse.data);
      if (leaguesResponse.data && leaguesResponse.data.content) {
        this.availableLeagues = leaguesResponse.data.content.map((league: any) => ({
          uid: league.uid,
          name: league.name,
        }));
        console.log('[HOME] availableLeagues:', this.availableLeagues);
        if (this.availableLeagues.length > 0) {
          this.selectedLeague = this.availableLeagues[0].uid;
          console.log('[HOME] selectedLeague:', this.selectedLeague);
          // 리그 데이터 즉시 로드
          await this.loadLeagueData();
        } else {
          this.selectedLeague = '';
          this.leagueTable = [];
          this.upcomingMatches = [];
          this.recentMatches = [];
        }
      }

      // 팀 카드 로드 (일반 매치 + 게스트 모집)
      await this.loadTeamCards();
    } catch (error) {
      console.error('홈 데이터 로드 실패:', error);
    } finally {
      this.isLoading = false;
    }
  }

  /** 내 팀의 다가오는 매치 (로그인 안 했거나 팀이 없으면 빈 목록) */
  private async loadMyTeamUpcomingMatches(): Promise<any[]> {
    try {
      const teamRes = await getMyTeams();
      const teamData = teamRes.data;
      const team = Array.isArray(teamData) ? teamData[0] : teamData;
      if (!team || !team.uid) return [];
      const fmt = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
      const today = new Date();
      const until = new Date(today.getTime() + 30 * 24 * 60 * 60 * 1000);
      const res = await getMyTeamMatches(team.uid, { startDate: fmt(today), endDate: fmt(until), size: 50 });
      const list = res.data?.content || res.data || [];
      return list
        .filter((m: any) => m.status !== 'COMPLETED' && m.status !== 'CANCELLED')
        .filter((m: any) => !isMatchEnded(m.matchDate, m.matchTime, m.durationHours))
        .slice(0, 10);
    } catch (e) {
      return [];
    }
  }

  private async loadTeamCards(): Promise<void> {
    try {
      const regionParams: any = {};
      if (this.effectiveRegion) {
        regionParams.regionCode = this.effectiveRegion;
      }

      // 일반 매치(친선·자체)는 팀 안에서 하는 경기라 **내 팀 매치만** 보여준다(2026-12-12).
      // 예전엔 지역의 모든 팀 매치가 떠서 다른 팀 사람이 남의 팀 경기에 신청할 수 있었다. 게스트 모집은 그대로 모두에게 보인다.
      const [myMatches, guestRes] = await Promise.all([
        this.loadMyTeamUpcomingMatches(),
        getGuestRecruitmentList({ ...regionParams, status: 'RECRUITING', size: 10 }),
      ]);

      const matchCards: HomeCard[] = myMatches.map((m: any): HomeCard => {
        const dateInfo = this.formatMatchDate(m.matchDate);
        return {
          uid: m.uid,
          cardType: 'MATCH',
          teamName: m.hostTeamName || '',
          teamLogo: (() => {
            const raw = m.hostTeamLogoUrl;
            if (!raw) return this.getTeamLogo(m.hostTeamName || '');
            return fileUrl(raw, THUMB.SMALL);
          })(),
          matchDate: dateInfo.date,
          matchDay: dateInfo.day,
          matchTime: this.formatMatchTime(m.matchTime),
          matchDateRaw: m.matchDate || '',
          matchTimeRaw: m.matchTime || '',
          stadiumName: m.stadiumName || '',
          matchFormat: m.matchFormat || '',
          fee: m.fee || 0,
        };
      });

      // 경기 시작 시각이 지난 모집은 상태값이 RECRUITING이어도 신청할 수 없으니 빼고 보여준다(2026-12)
      const guestCards: HomeCard[] = (guestRes.data?.content || [])
        .filter((g: any) => !(matchTimestamp(g.matchDate, g.matchTime) <= Date.now()))
        .map((g: any): HomeCard => {
        const dateInfo = this.formatMatchDate(g.matchDate);
        const posLabels: Record<string, string> = { FIELD: '필드', GK: '골키퍼', ANY: '포지션 무관' };
        return {
          uid: g.uid,
          cardType: 'GUEST',
          teamName: g.teamName || '',
          teamLogo: (() => {
            const raw = g.teamLogoUrl;
            if (!raw) return this.getTeamLogo(g.teamName || '');
            return fileUrl(raw, THUMB.SMALL);
          })(),
          matchDate: dateInfo.date,
          matchDay: dateInfo.day,
          matchTime: this.formatMatchTime(g.matchTime),
          matchDateRaw: g.matchDate || '',
          matchTimeRaw: g.matchTime || '',
          stadiumName: g.stadiumName || '',
          fee: g.fee || 0,
          positionType: g.positionType || '',
          positionLabel: posLabels[g.positionType] || '',
        };
      });

      // 날짜+시간순 정렬
      const byDateTime = (a: HomeCard, b: HomeCard) => (`${a.matchDateRaw} ${a.matchTimeRaw}`).localeCompare(`${b.matchDateRaw} ${b.matchTimeRaw}`);
      this.teamCards = [...matchCards, ...guestCards].sort(byDateTime);
    } catch (error) {
      console.warn('팀 카드 로드 실패:', error);
      this.teamCards = [];
    }

    // 모집 중인 팀 로드
    try {
      const recruitParams: any = {
        size: 10,
      };
      if (this.effectiveRegion) {
        recruitParams.regionCode = this.effectiveRegion;
      }
      const recruitRes = await getRecruitingTeams(recruitParams);
      const data = recruitRes.data || recruitRes;
      this.recruitingTeams = data.content || [];
    } catch (e) {
      this.recruitingTeams = [];
    }
  }

  private async loadLeagueData(): Promise<void> {
    console.log('[HOME] loadLeagueData() 호출, selectedLeague:', this.selectedLeague);
    try {
      // 리그 순위표 로드
      const standingsResponse = await getLeagueStandings(this.selectedLeague);
      console.log('[HOME] 순위표 응답:', standingsResponse.data);
      const standings = standingsResponse.data || [];
      if (Array.isArray(standings)) {
        this.leagueTable = standings.map((team: any) => ({
          teamCode: team.teamCode,
          name: team.teamName,
          logo: this.resolveLogoUrl(team.teamLogoUrl, team.teamName),
          played: team.played,
          wins: team.wins,
          draws: team.draws,
          losses: team.losses,
          points: team.points,
          goals: team.goalsFor,
          conceded: team.goalsAgainst,
          difference: team.goalDifference,
        }));
      }

      await this.loadScheduleOnly();
    } catch (error) {
      console.warn('리그 데이터 로드 실패:', error);
    }
  }

  private async loadScheduleOnly(): Promise<void> {
    this.recentMatches = [];
    this.upcomingMatches = [];
    try {
      const year = this.currentYear;
      const month = this.currentMonthIndex + 1;
      const scheduleResponse = await getLeagueSchedule(this.selectedLeague, { year, month });
      console.log('[HOME] 일정 응답:', scheduleResponse.data);

      const allMatches = Array.isArray(scheduleResponse.data) ? scheduleResponse.data : [];
      const sortKey = (m: any) => `${m.matchDate || '9999-12-31'} ${m.matchTime || '99:99'}`;

      this.recentMatches = allMatches
        .filter((m: any) => m.status === 'COMPLETED')
        .sort(byNearest((m: any) => matchTimestamp(m.matchDate, m.matchTime)))
        .map((match: any) => this.transformMatch(match, true));

      this.upcomingMatches = allMatches
        .filter((m: any) => m.status !== 'COMPLETED')
        .sort(byNearest((m: any) => matchTimestamp(m.matchDate, m.matchTime)))
        .map((match: any) => this.transformMatch(match, false));
    } catch (error) {
      console.warn('일정 로드 실패:', error);
    }
  }

  private transformMatch(match: any, includeScore: boolean): Match {
    const matchObj: Match = {
      uid: match.uid || '',
      date: this.formatDate(match.matchDate),
      day: this.getDayOfWeek(match.matchDate),
      time: hhmm(match.matchTime),
      location: match.stadiumName || '',
      homeTeam: match.homeTeamName || '',
      awayTeam: match.awayTeamName || '',
      homeLogo: this.resolveLogoUrl(match.homeTeamLogoUrl, match.homeTeamName),
      awayLogo: this.resolveLogoUrl(match.awayTeamLogoUrl, match.awayTeamName),
    };
    if (includeScore) {
      matchObj.homeScore = match.homeScore ?? 0;
      matchObj.awayScore = match.awayScore ?? 0;
    }
    return matchObj;
  }

  private resolveLogoUrl(raw: string | null | undefined, name: string): string {
    if (!raw) return this.getTeamLogo(name || '');
    return fileUrl(raw, THUMB.SMALL);
  }

  private formatDate(dateStr: string): string {
    if (!dateStr) return '';
    const date = new Date(dateStr);
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${month}월 ${day}일`;
  }

  private getDayOfWeek(dateStr: string): string {
    if (!dateStr) return '';
    const days = ['일', '월', '화', '수', '목', '금', '토'];
    const date = new Date(dateStr);
    return days[date.getDay()];
  }

  private getTeamLogo(teamName: string): string {
    if (!teamName) return 'https://ui-avatars.com/api/?name=?&background=061da1&color=fff&size=60';
    const initials = teamName.slice(0, 2);
    const bgColors = ['061da1', '0066cc', 'cc0000', 'ff6600', '00cc66', 'ffd700'];
    const colorIndex = teamName.charCodeAt(0) % bgColors.length;
    return `https://ui-avatars.com/api/?name=${encodeURIComponent(initials)}&background=${bgColors[colorIndex]}&color=fff&size=60`;
  }

  private formatMatchDate(dateStr: string): { date: string, day: string } {
    if (!dateStr) return { date: '', day: '' };
    const date = new Date(dateStr);
    const dayNames = ['일', '월', '화', '수', '목', '금', '토'];
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return {
      date: `${month}월 ${day}일`,
      day: dayNames[date.getDay()],
    };
  }

  private formatMatchFormat(format: string): string {
    const map: Record<string, string> = {
      ONE_VS_ONE: '1 vs 1',
      TWO_VS_TWO: '2 vs 2',
      THREE_VS_THREE: '3 vs 3',
      FOUR_VS_FOUR: '4 vs 4',
      FIVE_VS_FIVE: '5 vs 5',
      SIX_VS_SIX: '6 vs 6',
      SEVEN_VS_SEVEN: '7 vs 7',
    };
    return map[format] || format;
  }

  private formatMatchTime(timeStr: string): string {
    if (!timeStr) return '';
    const parts = timeStr.split(':');
    if (parts.length < 2) return timeStr;
    const hour = parseInt(parts[0], 10);
    const minute = parts[1];
    const period = hour < 12 ? 'Am' : 'Pm';
    let displayHour = hour;
    if (hour > 12) {
      displayHour = hour - 12;
    } else if (hour === 0) {
      displayHour = 12;
    }
    return `${period} ${String(displayHour).padStart(2, '0')}:${minute}`;
  }

  private toggleLeagueStatus(): void {
    this.showLeagueStatus = !this.showLeagueStatus;
    if (this.showLeagueStatus) {
      this.sectionTop = this.expandedTop;
      this.isExpanded = true;
    }
  }

  get sectionStyle(): Record<string, string> {
    if (this.sectionTop !== null) {
      return { top: `${this.sectionTop}px`, transition: this.isDragging ? 'none' : 'top 0.3s ease' };
    }
    return {};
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

  private navigateToMatchDetail(match: Match): void {
    this.$router.push({
      path: `/match-detail/${match.uid}`,
      query: {
        type: 'league',
        leagueUid: this.selectedLeague,
      },
    });
  }

  private navigateToCardDetail(card: HomeCard): void {
    const type = card.cardType === 'GUEST' ? 'guest' : 'match';
    this.$router.push({
      path: `/match-detail/${card.uid}`,
      query: { type },
    });
  }
}
</script>

<style scoped>
/* Styles moved to style.css - Home Page Specific Styles section */

.league-section {
  will-change: top;
}

.league-section .league-section-handle {
  touch-action: none;
}

.team-card {
  min-height: 100px;
  max-height: 120px;
  padding: 12px 16px !important;
}

.team-card-left {
  flex-shrink: 0;
}

.team-card-right {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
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
  padding: 2px 6px;
  border-radius: 4px;
  line-height: 1;
}

.team-tags {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
}

.team-tags .tag {
  font-size: 15px;
  padding: 2px 6px;
  line-height: 1.2;
}

.match-teams-names {
  font-size: 17px;
  font-weight: 600;
  color: #333;
  margin-bottom: 2px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  line-height: 1.3;
}

.team-match-info {
  font-size: 15px;
  color: #666;
  line-height: 1.3;
}

.team-location {
  font-size: 15px;
  color: #999;
  display: flex;
  align-items: center;
  gap: 4px;
  line-height: 1.3;
}

.tag-match {
  background: rgba(6, 29, 161, 0.1) !important;
  color: #061da1 !important;
}

.tag-guest {
  background: rgba(0, 180, 100, 0.1) !important;
  color: #00b464 !important;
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

.league-empty-message {
  text-align: center;
  padding: 30px 16px;
  color: #888;
  font-size: 16px;
  background: rgba(255, 255, 255, 0.6);
  border-radius: 12px;
  margin: 8px 0;
}

/* Recruiting Teams Section */
.recruit-section {
  padding: 16px 20px;
}

.recruit-section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.recruit-section-header .section-title {
  margin: 0;
}

.see-all-btn {
  background: none;
  border: none;
  color: #061da1;
  font-size: 16px;
  font-weight: 600;
  cursor: pointer;
  padding: 4px 0;
}

.recruit-cards-scroll {
  display: flex;
  gap: 12px;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
  padding-bottom: 4px;
}

.recruit-cards-scroll::-webkit-scrollbar {
  display: none;
}

.recruit-mini-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 80px;
  max-width: 80px;
  cursor: pointer;
}

.recruit-mini-card:active {
  opacity: 0.7;
}

.recruit-mini-logo {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  overflow: hidden;
  background: #e9ecef;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 6px;
}

.mini-logo-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.mini-logo-icon {
  font-size: 26px;
  color: #adb5bd;
}

.recruit-mini-name {
  font-size: 15px;
  font-weight: 600;
  color: #333;
  text-align: center;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 100%;
}

.recruit-mini-region {
  font-size: 15px;
  color: #999;
  text-align: center;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 100%;
}
</style>
