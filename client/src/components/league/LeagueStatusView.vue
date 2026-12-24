<template>
  <div class="league-status-view">
    <h3 class="status-title">리그 현황</h3>
    <!-- League Select Filter -->
    <div class="league-filter-row">
      <el-select
        v-model="selectedLeagueUid"
        placeholder="리그 선택"
        size="small"
        class="league-filter-select"
        popper-class="league-filter-select-popper"
        @change="onLeagueSelect"
      >
        <el-option
          v-for="league in availableLeagues"
          :key="league.uid"
          :label="league.name"
          :value="league.uid"
        ></el-option>
      </el-select>
    </div>
    <!-- Calendar Navigation -->
    <div class="calendar-nav">
      <i class="el-icon-arrow-left" @click="previousMonth"></i>
      <span
        class="current-month current-month--toggle"
        :title="standingsMode === 'monthly' ? '전체 순위표 보기' : '월별 순위표로 돌아가기'"
        @click="toggleStandingsMode"
      >{{ standingsLabel }}</span>
      <i class="el-icon-arrow-right" @click="nextMonth"></i>
    </div>

    <!-- League Table -->
    <div v-if="isLoading" class="loading-container">
      <i class="el-icon-loading"></i> 로딩 중...
    </div>
    <template v-else>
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
            <tr
              v-for="(team, index) in leagueTable"
              :key="index"
              class="team-row"
              :class="{ 'team-row--deleted': team.deleted }"
              @click="navigateToTeam(team)"
            >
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
        <div v-if="recentMatches.length === 0" class="empty-message">
          최근 경기 결과가 없습니다.
        </div>
        <div v-for="(match, index) in recentMatches" :key="index" class="past-match-card" @click="goToMatchDetail(match)">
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
    </template>
  </div>
</template>

<script lang="ts">
import {
  Vue, Component, Watch, Prop,
} from 'vue-property-decorator';
import {
  getLeagueList, getLeagueStandings, getLeagueStandingsByMonth, getLeagueSchedule, getLeagueAllMatches, getLeagueDetail,
} from '@/api/league';
import { fileUrl, THUMB } from '@/utils/fileUrl';
import { byNearest, matchTimestamp } from '@/utils/sortByNearest';

interface LeagueTeam {
  teamCode?: string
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
  deleted: boolean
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

@Component({})
export default class LeagueStatusView extends Vue {
  @Prop({ default: '' }) private selectedRegion!: string

  private currentYear = new Date().getFullYear()

  private currentMonthIndex = new Date().getMonth()

  private suppressMonthWatch = false

  private standingsMode: 'monthly' | 'all' = 'monthly'

  private isLoading = false

  private currentLeagueUid = ''

  private selectedLeagueUid = ''

  private availableLeagues: { uid: string, name: string }[] = []

  private leagueTable: LeagueTeam[] = []

  private recentMatches: Match[] = []

  get currentMonth(): string {
    return `${this.currentYear}년 ${this.currentMonthIndex + 1}월`;
  }

  get standingsLabel(): string {
    return this.standingsMode === 'monthly' ? this.currentMonth : '전체';
  }

  async created() {
    await this.loadLeagueData();
  }

  @Watch('selectedRegion')
  async onRegionChange() {
    await this.loadLeagueData();
  }

  @Watch('currentMonthIndex')
  async onMonthChange() {
    if (this.suppressMonthWatch) return;
    if (!this.currentLeagueUid) return;
    // '전체' 모드에서는 달을 옮겨도 순위표·경기 목록 모두 전체 기준이라 다시 불러올 필요 없음
    if (this.standingsMode !== 'monthly') return;
    await this.loadScheduleData();
    await this.loadStandingsData();
  }

  private async onLeagueSelect(): Promise<void> {
    this.currentLeagueUid = this.selectedLeagueUid;
    await this.jumpToMostRecentResultMonth();
    await this.loadStandingsData();
  }

  /** 가운데 월 라벨 클릭 시 순위표+경기 목록을 "월별" ↔ "전체"로 함께 전환 */
  private async toggleStandingsMode(): Promise<void> {
    this.standingsMode = this.standingsMode === 'monthly' ? 'all' : 'monthly';
    await Promise.all([this.loadStandingsData(), this.loadScheduleData()]);
  }

  /**
   * 달력 기본값을 오늘 날짜가 아니라 "가장 최근 완료 경기가 있었던 달"로 맞춤.
   * 리그 일정이 지난 달/시즌에 몰려 있으면 오늘 날짜 기준으로는 항상 빈 목록만 보였음.
   */
  private async jumpToMostRecentResultMonth(): Promise<void> {
    try {
      const detailResponse = await getLeagueDetail(this.currentLeagueUid);
      const recentResults = detailResponse.data?.recentResults || [];
      const latestMatchDate = recentResults[0]?.matchDate;
      if (latestMatchDate) {
        const date = new Date(latestMatchDate);
        this.suppressMonthWatch = true;
        this.currentYear = date.getFullYear();
        this.currentMonthIndex = date.getMonth();
        this.$nextTick(() => { this.suppressMonthWatch = false; });
      }
    } catch (error) {
      // 조회 실패 시 오늘 날짜 기준으로 계속 진행
    }
    await this.loadScheduleData();
  }

  private goToMatchDetail(match: Match): void {
    this.$router.push({
      path: `/match-detail/${match.uid}`,
      query: {
        type: 'league',
        leagueUid: this.currentLeagueUid,
      },
    });
  }

  private navigateToTeam(team: LeagueTeam): void {
    if (team.deleted || !team.teamCode) return;
    this.$router.push(`/team/${team.teamCode}`);
  }

  private async loadLeagueData(): Promise<void> {
    this.isLoading = true;
    try {
      const params: any = {};
      if (this.selectedRegion) {
        params.regionCode = this.selectedRegion;
      }
      const leagueResponse = await getLeagueList(params);
      const leagues = leagueResponse.data?.content || leagueResponse.data || [];

      this.availableLeagues = leagues.map((league: any) => ({
        uid: league.uid,
        name: league.name,
      }));

      if (leagues.length > 0) {
        this.currentLeagueUid = leagues[0].uid;
        this.selectedLeagueUid = leagues[0].uid;

        await this.jumpToMostRecentResultMonth();
        await this.loadStandingsData();
      } else {
        this.currentLeagueUid = '';
        this.selectedLeagueUid = '';
        this.leagueTable = [];
        this.recentMatches = [];
      }
    } catch (error) {
      this.$message.error('리그 정보를 불러오지 못했습니다.');
    } finally {
      this.isLoading = false;
    }
  }

  private resolveLogoUrl(raw: string | null | undefined, name: string): string {
    if (!raw) {
      const initials = (name || '??').substring(0, 2);
      return `https://ui-avatars.com/api/?name=${encodeURIComponent(initials)}&background=random&color=fff&size=40`;
    }
    return fileUrl(raw, THUMB.SMALL);
  }

  private async loadStandingsData(): Promise<void> {
    try {
      const standingsResponse = this.standingsMode === 'monthly'
        ? await getLeagueStandingsByMonth(this.currentLeagueUid, this.currentYear, this.currentMonthIndex + 1)
        : await getLeagueStandings(this.currentLeagueUid);
      const standings = standingsResponse.data || [];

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
        deleted: !!team.deleted,
      }));
    } catch (error) {
      this.$message.error('순위표를 불러오지 못했습니다.');
    }
  }

  private async loadScheduleData(): Promise<void> {
    try {
      const scheduleResponse = this.standingsMode === 'all'
        ? await getLeagueAllMatches(this.currentLeagueUid)
        : await getLeagueSchedule(this.currentLeagueUid, {
          year: this.currentYear,
          month: this.currentMonthIndex + 1,
        });
      const matches = scheduleResponse.data?.content || scheduleResponse.data || [];

      const dayNames = ['일요일', '월요일', '화요일', '수요일', '목요일', '금요일', '토요일'];

      const sortKey = (m: any) => `${m.matchDate || '9999-12-31'} ${m.matchTime || '99:99'}`;
      this.recentMatches = matches
        .filter((match: any) => match.status === 'COMPLETED')
        .slice()
        .sort(byNearest((m: any) => matchTimestamp(m.matchDate, m.matchTime)))
        .map((match: any) => {
          const matchDate = new Date(match.matchDate);
          return {
            uid: match.uid,
            date: `${String(matchDate.getMonth() + 1).padStart(2, '0')}월 ${String(matchDate.getDate()).padStart(2, '0')}일`,
            day: dayNames[matchDate.getDay()],
            time: match.matchTime,
            location: match.stadiumName,
            homeTeam: match.homeTeamName,
            awayTeam: match.awayTeamName,
            homeLogo: this.resolveLogoUrl(match.homeTeamLogoUrl, match.homeTeamName),
            awayLogo: this.resolveLogoUrl(match.awayTeamLogoUrl, match.awayTeamName),
            homeScore: match.homeScore,
            awayScore: match.awayScore,
          };
        });
    } catch (error) {
      this.$message.error('일정을 불러오지 못했습니다.');
    }
  }

  private previousMonth(): void {
    this.standingsMode = 'monthly';
    if (this.currentMonthIndex === 0) {
      this.currentMonthIndex = 11;
      this.currentYear -= 1;
    } else {
      this.currentMonthIndex -= 1;
    }
  }

  private nextMonth(): void {
    this.standingsMode = 'monthly';
    if (this.currentMonthIndex === 11) {
      this.currentMonthIndex = 0;
      this.currentYear += 1;
    } else {
      this.currentMonthIndex += 1;
    }
  }
}
</script>

<style scoped>
.league-status-view {
  padding: 0 20px;
}

.loading-container {
  text-align: center;
  padding: 40px;
  color: #999;
  font-size: 17px;
}

.empty-message {
  text-align: center;
  padding: 40px;
  color: #999;
  font-size: 17px;
}

.league-filter-row {
  margin: 8px 0;
}

.league-filter-select {
  width: 100%;
}

::v-deep .league-filter-select .el-input__inner {
  border-radius: 8px;
  font-size: 16px;
}

/* 순위표 행 클릭 가능 스타일 */
.team-row {
  cursor: pointer;
  transition: background-color 0.2s ease;
}

.team-row:hover {
  background-color: rgba(0, 122, 255, 0.05);
}

.team-row:active {
  background-color: rgba(0, 122, 255, 0.1);
}

.team-row--deleted {
  cursor: default;
  color: #999;
}

.team-row--deleted:hover,
.team-row--deleted:active {
  background-color: transparent;
}

.team-deleted-badge {
  margin-left: 6px;
  padding: 1px 6px;
  border-radius: 8px;
  background-color: #f2f2f2;
  color: #999;
  font-size: 15px;
}

.current-month--toggle {
  cursor: pointer;
  text-decoration: underline dotted;
  text-underline-offset: 3px;
}
</style>
