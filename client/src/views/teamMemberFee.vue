<template>
  <div class="team-member-fee-page">
    <div class="content">
      <!-- 탭 -->
      <div class="tab-bar">
        <button
          class="tab-button"
          :class="{ active: activeTab === 'members' }"
          @click="activeTab = 'members'"
        >
          회원 회비 현황
        </button>
        <button
          class="tab-button"
          :class="{ active: activeTab === 'monthly' }"
          @click="switchToMonthly"
        >
          월별 수입
        </button>
      </div>

      <!-- ── 회원 회비 현황 ── -->
      <template v-if="activeTab === 'members'">
        <div class="fee-summary">
          <div class="fee-summary-item">
            <span class="fee-summary-label">가입비</span>
            <span class="fee-summary-value">{{ joinFee ? `${formatCurrency(joinFee)}원` : '없음' }}</span>
          </div>
          <div class="fee-summary-item">
            <span class="fee-summary-label">월 회비</span>
            <span class="fee-summary-value">{{ monthlyFee ? `월 ${formatCurrency(monthlyFee)}원` : '없음' }}</span>
          </div>
          <div class="fee-summary-item">
            <span class="fee-summary-label">이번 달 미납</span>
            <span class="fee-summary-value" :class="{ danger: unpaidCount > 0 }">{{ unpaidCount }}명</span>
          </div>
        </div>

        <div class="filter-row">
          <button
            class="filter-chip"
            :class="{ active: !onlyUnpaid }"
            @click="onlyUnpaid = false"
          >
            전체 {{ members.length }}
          </button>
          <button
            class="filter-chip"
            :class="{ active: onlyUnpaid }"
            @click="onlyUnpaid = true"
          >
            미납 {{ unpaidCount }}
          </button>
        </div>

        <div v-if="membersLoading" class="loading-container">
          <i class="el-icon-loading"></i>
        </div>
        <div v-else-if="visibleMembers.length === 0" class="empty-text">
          {{ onlyUnpaid ? '미납 회원이 없습니다.' : '팀원이 없습니다.' }}
        </div>
        <div v-else class="member-list">
          <div
            v-for="m in visibleMembers"
            :key="m.userUid"
            class="member-card"
          >
            <div class="member-top">
              <img
                :src="(m.profileImageUrl || defaultAvatar(m.userName)) | thumb"
                :alt="m.userName"
                class="member-avatar"
              >
              <div class="member-info">
                <div class="member-name">
                  {{ m.userName || '이름 없음' }}
                  <span v-if="m.role === 'OWNER'" class="badge badge-owner">운영자</span>
                  <span v-else-if="m.role === 'MANAGER'" class="badge badge-manager">매니저</span>
                  <span v-if="m.status === 'PAYMENT_PENDING'" class="badge badge-warn">결제 대기</span>
                  <span v-else-if="m.status === 'LEAVE_PENDING'" class="badge badge-gray">탈퇴 신청</span>
                </div>
                <div class="member-joined">가입일 {{ formatDate(m.joinedDate) }}</div>
              </div>
              <button
                v-if="m.role !== 'OWNER'"
                class="kick-button"
                :disabled="kickingUid === m.userUid"
                @click="confirmKick(m)"
              >
                강제 탈퇴
              </button>
            </div>

            <div v-if="m.role !== 'OWNER' && (m.joinFeePaid !== null || m.subscriptionStatus !== null)" class="fee-chips">
              <span
                v-if="m.joinFeePaid !== null"
                class="fee-chip"
                :class="m.joinFeePaid ? 'ok' : 'ng'"
              >
                가입비 {{ m.joinFeePaid ? '납부' : '미납' }}
              </span>
              <template v-if="m.subscriptionStatus !== null">
                <span class="fee-chip" :class="m.currentMonthPaid ? 'ok' : 'ng'">
                  {{ currentMonthLabel }} 회비 {{ m.currentMonthPaid ? '납부' : '미납' }}
                </span>
                <span class="fee-chip" :class="subscriptionClass(m.subscriptionStatus)">
                  정기결제 {{ subscriptionLabel(m.subscriptionStatus) }}
                </span>
              </template>
            </div>
            <div v-if="m.role !== 'OWNER' && m.lastPaidDate" class="last-paid">
              마지막 회비 납부 {{ formatDate(m.lastPaidDate) }} · {{ formatCurrency(m.lastPaidAmount || 0) }}원
            </div>
          </div>
        </div>
      </template>

      <!-- ── 월별 수입 ── -->
      <template v-else>
        <div class="month-nav">
          <button class="month-arrow" @click="moveMonth(-1)">
            <i class="el-icon-arrow-left"></i>
          </button>
          <span class="month-label">{{ periodLabel }}</span>
          <button class="month-arrow" :disabled="isCurrentMonth" @click="moveMonth(1)">
            <i class="el-icon-arrow-right"></i>
          </button>
        </div>

        <div v-if="reportLoading" class="loading-container">
          <i class="el-icon-loading"></i>
        </div>
        <template v-else-if="report">
          <div class="total-card">
            <div class="total-label">
              총 수입
              <span class="settle-tag" :class="report.settlementStatus.toLowerCase()">
                {{ settlementLabel(report.settlementStatus) }}
              </span>
            </div>
            <div class="total-amount">{{ formatCurrency(report.totalAmount) }}원</div>
            <div v-if="report.totalAmount > 0" class="payout-breakdown">
              <div class="payout-line">
                <span>정산 수수료 ({{ formatRate(report.feeRate) }}%)</span>
                <span>−{{ formatCurrency(report.feeAmount) }}원</span>
              </div>
              <div v-if="report.transferFee > 0" class="payout-line">
                <span>송금 수수료</span>
                <span>−{{ formatCurrency(report.transferFee) }}원</span>
              </div>
              <div class="payout-line payout-line--total">
                <span>{{ report.settlementStatus === 'NONE' ? '예상 지급액' : '지급액' }}</span>
                <span>{{ formatCurrency(report.payoutAmount) }}원</span>
              </div>
            </div>
          </div>

          <div class="type-cards">
            <div class="type-card">
              <div class="type-label">가입비</div>
              <div class="type-amount">{{ formatCurrency(report.joinFeeAmount) }}원</div>
              <div class="type-count">{{ report.joinFeeCount }}건</div>
            </div>
            <div class="type-card">
              <div class="type-label">월 회비</div>
              <div class="type-amount">{{ formatCurrency(report.monthlyFeeAmount) }}원</div>
              <div class="type-count">{{ report.monthlyFeeCount }}건</div>
            </div>
            <div class="type-card">
              <div class="type-label">매치 참가비</div>
              <div class="type-amount">{{ formatCurrency(report.matchAmount) }}원</div>
              <div class="type-count">{{ report.matchCount }}건</div>
            </div>
            <div class="type-card">
              <div class="type-label">광고비</div>
              <div class="type-amount">{{ formatCurrency(report.sponsorshipAmount) }}원</div>
              <div class="type-count">{{ report.sponsorshipCount }}건</div>
            </div>
          </div>

          <p class="report-note">
            정산 기준 금액입니다. 매치 참가비는 경기 완료 후 {{ report.settlementDays }}일이 지나면 반영됩니다.
            정산금은 총 수입에서 정산 수수료와 송금 수수료(정산 1회당)를 뺀 금액이 매월 등록된 계좌로 지급됩니다.
            <template v-if="report.settlementStatus === 'NONE'">예상 지급액은 현재 수수료 기준이며, 정산 확정 시 달라질 수 있습니다.</template>
          </p>

          <div v-if="report.items.length === 0" class="empty-text">이 달의 수입 내역이 없습니다.</div>
          <div v-else class="item-list">
            <div
              v-for="(item, index) in report.items"
              :key="index"
              class="item-row"
            >
              <div class="item-main">
                <span class="item-type" :class="item.itemType.toLowerCase()">{{ itemTypeLabel(item.itemType) }}</span>
                <span class="item-name">{{ item.userName || '-' }}</span>
                <span v-if="item.itemType === 'MATCH'" class="item-desc">{{ item.stadiumName }} · {{ item.matchDate }}</span>
              </div>
              <div class="item-side">
                <span class="item-amount">{{ formatCurrency(item.amount) }}원</span>
                <span class="item-date">{{ formatDate(item.createdDate) }}</span>
              </div>
            </div>
          </div>
        </template>
      </template>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import { getTeamDetail, kickMember } from '@/api/team';
import {
  getMemberFeeStatus, getMonthlyReport, MemberFeeStatus, MonthlyReport,
} from '@/api/teamFee';

const toPeriod = (date: Date) => `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`;

@Component
export default class TeamMemberFee extends Vue {
  private teamUid = ''

  private activeTab: 'members' | 'monthly' = 'members'

  private joinFee: number | null = null

  private monthlyFee: number | null = null

  private members: MemberFeeStatus[] = []

  private membersLoading = false

  private onlyUnpaid = false

  private kickingUid = ''

  private period = toPeriod(new Date())

  private report: MonthlyReport | null = null

  private reportLoading = false

  get unpaidCount(): number {
    return this.members.filter((m) => this.isUnpaid(m)).length;
  }

  get visibleMembers(): MemberFeeStatus[] {
    return this.onlyUnpaid ? this.members.filter((m) => this.isUnpaid(m)) : this.members;
  }

  get currentMonthLabel(): string {
    return `${new Date().getMonth() + 1}월`;
  }

  get periodLabel(): string {
    const [y, m] = this.period.split('-');
    return `${y}년 ${Number(m)}월`;
  }

  get isCurrentMonth(): boolean {
    return this.period >= toPeriod(new Date());
  }

  async created(): Promise<void> {
    this.teamUid = (this.$route.query.teamUid as string) || '';
    if (!this.teamUid) {
      this.$message.error('팀 정보를 찾을 수 없습니다.');
      return;
    }
    await Promise.all([this.loadTeam(), this.loadMembers()]);
  }

  private async loadTeam(): Promise<void> {
    try {
      const res = await getTeamDetail(this.teamUid);
      this.joinFee = res.data?.joinFee || null;
      this.monthlyFee = res.data?.monthlyFee || null;
    } catch (e) {
      console.warn('팀 정보 조회 실패:', e);
    }
  }

  private async loadMembers(): Promise<void> {
    this.membersLoading = true;
    try {
      const res = await getMemberFeeStatus(this.teamUid);
      this.members = Array.isArray(res.data) ? res.data : [];
    } catch (e) {
      this.$message.error('회원 회비 현황을 불러오지 못했습니다.');
    } finally {
      this.membersLoading = false;
    }
  }

  private async loadReport(): Promise<void> {
    this.reportLoading = true;
    try {
      const res = await getMonthlyReport(this.teamUid, this.period);
      this.report = res.data;
    } catch (e) {
      this.report = null;
      this.$message.error(e?.response?.data?.message || '월별 수입을 불러오지 못했습니다.');
    } finally {
      this.reportLoading = false;
    }
  }

  private switchToMonthly(): void {
    this.activeTab = 'monthly';
    if (!this.report) this.loadReport();
  }

  private moveMonth(delta: number): void {
    const [y, m] = this.period.split('-').map(Number);
    this.period = toPeriod(new Date(y, m - 1 + delta, 1));
    this.loadReport();
  }

  // 연타 방지(2026-12-04) — 진행 중에 다시 누르면 무시. 예전엔 빠르게 두 번 누르면 같은 요청이 두 번 나갔다
  private confirmKickBusy = false;

  private async confirmKick(member: MemberFeeStatus): Promise<void> {
    if (this.confirmKickBusy) return;
    this.confirmKickBusy = true;
    try {
      await this.confirmKickOnce(member);
    } finally {
      this.confirmKickBusy = false;
    }
  }

  private async confirmKickOnce(member: MemberFeeStatus): Promise<void> {
    try {
      await this.$confirm(
        `${member.userName || '이 회원'} 님을 팀에서 강제 탈퇴시키겠습니까? 정기결제(월 회비)도 함께 해지되며 되돌릴 수 없습니다.`,
        '강제 탈퇴',
        { confirmButtonText: '강제 탈퇴', cancelButtonText: '취소', type: 'warning' },
      );
    } catch (e) {
      return;
    }
    this.kickingUid = member.userUid;
    try {
      await kickMember(this.teamUid, member.userUid);
      this.$message.success('강제 탈퇴 처리되었습니다.');
      this.members = this.members.filter((m) => m.userUid !== member.userUid);
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '강제 탈퇴 처리에 실패했습니다.');
    } finally {
      this.kickingUid = '';
    }
  }

  /** 가입비 미납이거나 이번 달 회비 미납 — 운영자 본인은 제외 */
  private isUnpaid(m: MemberFeeStatus): boolean {
    if (m.role === 'OWNER') return false;
    return m.joinFeePaid === false || m.currentMonthPaid === false;
  }

  private subscriptionLabel(status: string): string {
    const labels: Record<string, string> = {
      ACTIVE: '이용 중', PENDING: '첫 결제 대기', CANCELLED: '해지', NONE: '미등록',
    };
    return labels[status] || status;
  }

  private subscriptionClass(status: string): string {
    if (status === 'ACTIVE') return 'ok';
    if (status === 'PENDING') return 'warn';
    return 'ng';
  }

  private settlementLabel(status: string): string {
    const date = this.report && this.report.payoutDate;
    if (status === 'REQUESTED' && date) {
      // 지급일이 지났는데 아직 송금 예정이면 이니시스에서 송금되지 않은 것(잔액 부족 등) — 관리자가 재요청 처리
      if (date < this.todayYmd()) return '지급 지연';
      return `송금 예정 ${Number(date.substring(4, 6))}/${Number(date.substring(6, 8))}`;
    }
    const labels: Record<string, string> = {
      COMPLETED: '지급 완료',
      REQUESTED: '송금 예정',
      REQUESTING: '지급 처리 중',
      PENDING: '정산 확정',
      FAILED: '지급 지연',
    };
    return labels[status] || '정산 전';
  }

  private todayYmd(): string {
    const d = new Date();
    return `${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}${String(d.getDate()).padStart(2, '0')}`;
  }

  private itemTypeLabel(type: string): string {
    const labels: Record<string, string> = {
      MATCH: '매치',
      MONTHLY_FEE: '월 회비',
      JOIN_FEE: '가입비',
      SPONSORSHIP: '광고비',
    };
    return labels[type] || type;
  }

  private formatRate(value: number | null): string {
    return String(Number(value || 0));
  }

  private formatDate(value: string | null): string {
    if (!value) return '-';
    return value.substring(0, 10).replace(/-/g, '.');
  }

  private formatCurrency(value: number): string {
    return Number(value || 0).toLocaleString();
  }

  private defaultAvatar(name: string | null): string {
    return `https://ui-avatars.com/api/?name=${encodeURIComponent((name || '?').substring(0, 2))}&background=061da1&color=fff&size=80`;
  }
}
</script>

<style scoped>
/* authLayout이 height:100vh + overflow:hidden 이라 페이지가 직접 스크롤 컨테이너가 돼야 함 */
.team-member-fee-page {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  background: #f5f6fa;
}

.content {
  width: 100%;
  box-sizing: border-box;
  text-align: left;
  padding: 70px 16px 24px;
  max-width: 500px;
  margin: 0 auto;
}

/* 레이아웃이 자식을 가운데 정렬로 줄이므로 섹션은 가로를 꽉 채움 */
.content > * {
  width: 100%;
  box-sizing: border-box;
}

.loading-container {
  display: flex;
  justify-content: center;
  padding: 60px 0;
  color: #999;
  font-size: 28px;
}

.empty-text {
  text-align: center;
  color: #999;
  font-size: 17px;
  padding: 48px 0;
}

/* 탭 */
.tab-bar {
  display: flex;
  background: #fff;
  border-radius: 10px;
  padding: 4px;
  margin-bottom: 12px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.tab-button {
  flex: 1;
  border: none;
  background: none;
  padding: 10px 0;
  font-size: 17px;
  font-weight: 600;
  color: #888;
  border-radius: 8px;
  cursor: pointer;
}

.tab-button.active {
  background: #061da1;
  color: #fff;
}

/* 회비 요약 */
.fee-summary {
  display: flex;
  background: #fff;
  border-radius: 10px;
  padding: 14px 8px;
  margin-bottom: 12px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.fee-summary-item {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.fee-summary-label {
  font-size: 15px;
  color: #888;
}

.fee-summary-value {
  font-size: 17px;
  font-weight: 700;
  color: #222;
}

.fee-summary-value.danger {
  color: #e53935;
}

.filter-row {
  display: flex;
  gap: 8px;
  margin-bottom: 10px;
}

.filter-chip {
  border: 1px solid #ddd;
  background: #fff;
  border-radius: 16px;
  padding: 6px 14px;
  font-size: 16px;
  color: #555;
  cursor: pointer;
}

.filter-chip.active {
  border-color: #061da1;
  color: #061da1;
  font-weight: 700;
}

/* 회원 카드 */
.member-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.member-card {
  background: #fff;
  border-radius: 10px;
  padding: 14px 16px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.member-top {
  display: flex;
  align-items: center;
  gap: 12px;
}

.member-avatar {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  object-fit: cover;
  flex-shrink: 0;
}

.member-info {
  flex: 1;
  min-width: 0;
}

.member-name {
  font-size: 18px;
  font-weight: 700;
  color: #222;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
}

.member-joined {
  font-size: 15px;
  color: #999;
  margin-top: 2px;
}

.badge {
  font-size: 15px;
  font-weight: 600;
  padding: 2px 6px;
  border-radius: 4px;
}

.badge-owner {
  background: #e8ecff;
  color: #061da1;
}

.badge-manager {
  background: #e8f5e9;
  color: #2e7d32;
}

.badge-warn {
  background: #fff3e0;
  color: #ef6c00;
}

.badge-gray {
  background: #eee;
  color: #666;
}

.kick-button {
  flex-shrink: 0;
  border: 1px solid #e53935;
  background: #fff;
  color: #e53935;
  border-radius: 6px;
  padding: 6px 10px;
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
}

.kick-button:disabled {
  opacity: 0.5;
}

.fee-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.fee-chip {
  font-size: 15px;
  padding: 3px 8px;
  border-radius: 12px;
  font-weight: 600;
}

.fee-chip.ok {
  background: #e8f5e9;
  color: #2e7d32;
}

.fee-chip.ng {
  background: #ffebee;
  color: #c62828;
}

.fee-chip.warn {
  background: #fff3e0;
  color: #ef6c00;
}

.last-paid {
  font-size: 15px;
  color: #888;
  margin-top: 8px;
}

/* 월별 수입 */
.month-nav {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 20px;
  margin-bottom: 12px;
}

.month-arrow {
  border: none;
  background: #fff;
  width: 32px;
  height: 32px;
  border-radius: 50%;
  font-size: 19px;
  color: #333;
  cursor: pointer;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.08);
}

.month-arrow:disabled {
  opacity: 0.3;
  cursor: default;
}

.month-label {
  font-size: 20px;
  font-weight: 700;
  color: #222;
}

.total-card {
  background: #061da1;
  color: #fff;
  border-radius: 12px;
  padding: 18px 20px;
  margin-bottom: 10px;
}

.total-label {
  font-size: 16px;
  opacity: 0.9;
  display: flex;
  align-items: center;
  gap: 8px;
}

.total-amount {
  font-size: 26px;
  font-weight: 800;
  margin-top: 6px;
}

.settle-tag {
  font-size: 15px;
  padding: 2px 8px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.2);
}

.settle-tag.completed {
  background: #4caf50;
}

.payout-breakdown {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px solid rgba(255, 255, 255, 0.25);
  font-size: 16px;
}

.payout-line {
  display: flex;
  justify-content: space-between;
  opacity: 0.85;
  margin-top: 4px;
}

.payout-line--total {
  opacity: 1;
  font-weight: 700;
  font-size: 18px;
  margin-top: 8px;
}

.type-cards {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
  margin-bottom: 8px;
}

.type-card {
  background: #fff;
  border-radius: 10px;
  padding: 12px 10px;
  text-align: center;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.type-label {
  font-size: 15px;
  color: #888;
}

.type-amount {
  font-size: 17px;
  font-weight: 700;
  color: #222;
  margin-top: 4px;
  word-break: keep-all;
}

.type-count {
  font-size: 15px;
  color: #aaa;
  margin-top: 2px;
}

.report-note {
  font-size: 15px;
  color: #999;
  margin: 4px 2px 12px;
  line-height: 1.5;
}

.item-list {
  background: #fff;
  border-radius: 10px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.item-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  padding: 12px 14px;
  border-bottom: 1px solid #f0f0f0;
}

.item-row:last-child {
  border-bottom: none;
}

.item-main {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.item-type {
  font-size: 15px;
  font-weight: 700;
  padding: 2px 6px;
  border-radius: 4px;
  background: #e8ecff;
  color: #061da1;
}

.item-type.monthly_fee {
  background: #e8f5e9;
  color: #2e7d32;
}

.item-type.join_fee {
  background: #fff3e0;
  color: #ef6c00;
}

.item-type.sponsorship {
  background: #fce4ec;
  color: #c2185b;
}

.item-name {
  font-size: 17px;
  font-weight: 600;
  color: #222;
}

.item-desc {
  width: 100%;
  font-size: 15px;
  color: #999;
}

.item-side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  flex-shrink: 0;
}

.item-amount {
  font-size: 17px;
  font-weight: 700;
  color: #222;
}

.item-date {
  font-size: 15px;
  color: #aaa;
  margin-top: 2px;
}
</style>
