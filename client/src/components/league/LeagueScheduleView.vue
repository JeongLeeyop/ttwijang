<template>
  <div class="league-schedule-view">
    <div class="league-header">
      <div class="league-title-row">
        <el-select
          v-model="selectedLeague"
          placeholder="리그 선택"
          size="small"
          class="league-select"
          popper-class="league-select-popper"
          @change="onLeagueChange"
        >
          <el-option
            v-for="league in leagues"
            :key="league.uid"
            :label="league.name"
            :value="league.uid"
          ></el-option>
        </el-select>
        <span class="league-title-text">경기 일정</span>
      </div>
      <div class="league-button-row">
        <button class="status-button" @click="$emit('navigate', 'status')">현황보기</button>
      </div>
    </div>
    <div v-if="isLoading" class="loading-container">
      <i class="el-icon-loading"></i> 로딩 중...
    </div>
    <div v-else class="match-cards">
      <div v-if="upcomingMatches.length === 0" class="empty-message">
        예정된 경기가 없습니다.
      </div>
      <div
        v-for="(match, index) in upcomingMatches"
        :key="index"
        class="match-card"
        @click="goToMatchDetail(match)"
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
</template>

<script lang="ts">
import {
  Vue, Component, Watch, Prop,
} from 'vue-property-decorator';
import { getLeagueList, getLeagueSchedule } from '@/api/league';
import { fileUrl, THUMB } from '@/utils/fileUrl';
import { byNearest, matchTimestamp } from '@/utils/sortByNearest';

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

interface LeagueOption {
  uid: string
  name: string
}

@Component({})
export default class LeagueScheduleView extends Vue {
  @Prop({ default: '' }) private selectedRegion!: string

  private currentYear = new Date().getFullYear()

  private currentMonthIndex = new Date().getMonth()

  private isLoading = false

  private leagues: LeagueOption[] = []

  private selectedLeague = ''

  private upcomingMatches: Match[] = []

  async created() {
    await this.loadLeagues();
  }

  @Watch('selectedRegion')
  async onRegionChange() {
    await this.loadLeagues();
  }

  @Watch('selectedLeague')
  async onLeagueChange() {
    if (this.selectedLeague) {
      await this.loadScheduleData();
    }
  }

  private goToMatchDetail(match: Match): void {
    this.$router.push({
      path: `/match-detail/${match.uid}`,
      query: {
        type: 'league',
        leagueUid: this.selectedLeague,
      },
    });
  }

  @Watch('currentMonthIndex')
  async onMonthChange() {
    if (this.selectedLeague) {
      await this.loadScheduleData();
    }
  }

  private async loadLeagues(): Promise<void> {
    this.isLoading = true;
    try {
      const params: any = {};
      if (this.selectedRegion) {
        params.regionCode = this.selectedRegion;
      }
      const response = await getLeagueList(params);
      const leagueList = response.data?.content || response.data || [];

      this.leagues = leagueList.map((league: any) => ({
        uid: league.uid,
        name: league.name,
      }));

      if (this.leagues.length > 0) {
        if (this.selectedLeague === this.leagues[0].uid) {
          await this.loadScheduleData();
        } else {
          this.selectedLeague = this.leagues[0].uid;
        }
      } else {
        this.selectedLeague = '';
        this.upcomingMatches = [];
      }
    } catch (error) {
      console.error('Failed to load leagues:', error);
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

  private async loadScheduleData(): Promise<void> {
    if (!this.selectedLeague) return;

    this.isLoading = true;
    try {
      const response = await getLeagueSchedule(this.selectedLeague, {
        year: this.currentYear,
        month: this.currentMonthIndex + 1,
      });
      const matches = response.data?.content || response.data || [];

      const dayNames = ['일요일', '월요일', '화요일', '수요일', '목요일', '금요일', '토요일'];

      this.upcomingMatches = matches
        .filter((match: any) => match.status === 'SCHEDULED')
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
          };
        });
    } catch (error) {
      console.error('Failed to load schedule data:', error);
    } finally {
      this.isLoading = false;
    }
  }
}
</script>

<style scoped>
.league-schedule-view {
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
</style>
