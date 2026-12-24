<template>
  <div class="content cash-history-page">
    <div class="history-container">
      <!-- Balance Card -->
      <div class="balance-card">
        <div class="balance-label">나의 캐쉬 (포인트)</div>
        <div class="balance-display">
          <span class="balance-value">{{ formatCurrency(currentBalance) }}</span>
          <span class="balance-unit">원</span>
        </div>
        <div class="balance-actions">
          <button class="action-btn charge-btn" @click="goToCharge">
            충전하기
          </button>
          <button class="action-btn refund-btn" @click="goToRefund">
            환불 신청
          </button>
        </div>
      </div>

      <!-- Filter Tabs -->
      <div class="filter-section">
        <div class="filter-label">캐쉬 상세 내역</div>
        <div class="filter-tabs">
          <button
            v-for="tab in filterTabs"
            :key="tab.value"
            :class="['filter-tab', { active: activeFilter === tab.value }]"
            @click="changeFilter(tab.value)"
          >
            {{ tab.label }}
          </button>
        </div>
      </div>

      <!-- Transaction List -->
      <div class="transaction-list">
        <div v-if="isLoading" class="loading-state">
          <i class="el-icon-loading"></i>
          <span>내역을 불러오는 중...</span>
        </div>

        <template v-else-if="filteredTransactions.length > 0">
          <div
            v-for="item in filteredTransactions"
            :key="item.uid"
            class="transaction-item"
          >
            <div class="transaction-main">
              <div class="transaction-info">
                <span class="transaction-desc">
                  {{ parseDesc(item).title }}
                  <span v-if="isFailed(item)" class="transaction-failed-tag">결제 실패</span>
                </span>
                <span v-if="parseDesc(item).meta.length" class="transaction-meta">
                  {{ parseDesc(item).meta.join(' · ') }}
                </span>
                <span class="transaction-date">{{ formatDate(item.createdDate) }}</span>
              </div>
              <div :class="['transaction-amount', getAmountClass(item)]">
                {{ getAmountPrefix(item) }}{{ formatCurrency(item.amount) }}원
              </div>
            </div>
            <!-- 정산금처럼 '총액 − 수수료 = 실지급액' 계산이 붙은 건은 표로 풀어서 보여준다 -->
            <div v-if="parseDesc(item).breakdown" class="transaction-breakdown">
              <div
                v-for="(row, idx) in parseDesc(item).breakdown"
                :key="idx"
                :class="['breakdown-row', { 'is-total': row.total }]"
              >
                <span class="breakdown-label">
                  {{ row.label }}
                  <span v-if="row.note" class="breakdown-note">{{ row.note }}</span>
                </span>
                <span class="breakdown-value">{{ row.value }}</span>
              </div>
            </div>
          </div>
        </template>

        <div v-else class="empty-state">
          <i class="el-icon-document"></i>
          <span>내역이 없습니다.</span>
        </div>
      </div>

      <!-- Load More -->
      <div v-if="hasMore && !isLoading" class="load-more">
        <button class="load-more-btn" @click="loadMore">
          <i v-if="isLoadingMore" class="el-icon-loading"></i>
          {{ isLoadingMore ? '불러오는 중...' : '더 보기' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import { getWallet, getTransactions, Transaction } from '@/api/cash';

interface FilterTab {
  label: string
  value: string
}

interface BreakdownRow {
  label: string
  value: string
  note?: string
  total?: boolean
}

interface ParsedDesc {
  title: string
  meta: string[]
  breakdown: BreakdownRow[] | null
}

@Component({
  name: 'CashHistory',
})
export default class CashHistory extends Vue {
  private currentBalance = 0;

  private transactions: Transaction[] = [];

  private activeFilter = 'ALL';

  private isLoading = false;

  private isLoadingMore = false;

  private currentPage = 0;

  private pageSize = 20;

  private hasMore = false;

  /**
   * 잔액 변동 방향으로 나눈다 — 거래 타입으로 나누면 새 타입이 생길 때마다 어느 탭에도 안 잡히는
   * 항목이 생긴다. 실제로 REFUND(환불)·EXPIRE(소멸)·TEAM_FEE(월회비)가 '전체'에만 보이고
   * 나머지 탭 어디에도 없는 상태였음(2026-09 수정). 아래 세 갈래가 모든 거래를 빠짐없이 덮는다.
   */
  private filterTabs: FilterTab[] = [
    { label: '전체', value: 'ALL' },
    { label: '충전·적립', value: 'INCREASE' },
    { label: '사용·소멸', value: 'DECREASE' },
    { label: '팀 회비·정산', value: 'NEUTRAL' },
  ];

  get filteredTransactions(): Transaction[] {
    if (this.activeFilter === 'NEUTRAL') {
      return this.transactions.filter((t) => this.isNeutral(t));
    }
    if (this.activeFilter === 'DECREASE') {
      return this.transactions.filter((t) => !this.isNeutral(t) && this.isDecrease(t));
    }
    if (this.activeFilter === 'INCREASE') {
      return this.transactions.filter((t) => !this.isNeutral(t) && !this.isDecrease(t));
    }
    return this.transactions;
  }

  async created(): Promise<void> {
    await Promise.all([
      this.loadWallet(),
      this.loadTransactions(),
    ]);
  }

  private async loadWallet(): Promise<void> {
    try {
      const response = await getWallet();
      if (response.data) {
        this.currentBalance = response.data.balance || 0;
      }
    } catch (error) {
      console.warn('지갑 정보 로드 실패:', error);
    }
  }

  private async loadTransactions(): Promise<void> {
    this.isLoading = true;
    this.currentPage = 0;
    try {
      const response = await getTransactions({
        page: this.currentPage,
        size: this.pageSize,
      });
      if (response.data) {
        if (Array.isArray(response.data)) {
          this.transactions = response.data;
          this.hasMore = response.data.length >= this.pageSize;
        } else if (response.data.content) {
          this.transactions = response.data.content;
          this.hasMore = !response.data.last;
        } else {
          this.transactions = [];
          this.hasMore = false;
        }
      }
    } catch (error) {
      console.error('거래 내역 로드 실패:', error);
      this.$message.error('내역을 불러오는데 실패했습니다.');
    } finally {
      this.isLoading = false;
    }
  }

  private async loadMore(): Promise<void> {
    if (this.isLoadingMore) return;

    this.isLoadingMore = true;
    this.currentPage += 1;
    try {
      const response = await getTransactions({
        page: this.currentPage,
        size: this.pageSize,
      });
      if (response.data) {
        let newItems: Transaction[] = [];
        if (Array.isArray(response.data)) {
          newItems = response.data;
          this.hasMore = newItems.length >= this.pageSize;
        } else if (response.data.content) {
          newItems = response.data.content;
          this.hasMore = !response.data.last;
        }
        this.transactions = [...this.transactions, ...newItems];
      }
    } catch (error) {
      console.error('추가 내역 로드 실패:', error);
      this.currentPage -= 1;
    } finally {
      this.isLoadingMore = false;
    }
  }

  private changeFilter(filter: string): void {
    this.activeFilter = filter;
  }

  private formatCurrency(value: number): string {
    return value.toLocaleString('ko-KR');
  }

  private formatDate(dateStr: string): string {
    if (!dateStr) return '';
    const date = new Date(dateStr);
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    const hours = String(date.getHours()).padStart(2, '0');
    const minutes = String(date.getMinutes()).padStart(2, '0');
    return `${year}.${month}.${day} ${hours}:${minutes}`;
  }

  /**
   * 설명 문구를 제목 / 보조 정보 / 금액 계산표로 나눈다(2026-12, 가독성).
   * 서버는 "팀 정산금 지급 (팀명 · 2026-10 · 이니시스 지급대행 · 1,000원 − 수수료 32원(3.2%) − 송금 수수료 500원 = 468원)"
   * 처럼 한 줄로 저장한다(SettlementPayoutService.recordPayout). 괄호가 없거나 모양이 다르면 원문 그대로 제목에 둔다.
   */
  private parseDesc(item: Transaction): ParsedDesc {
    const raw = (item.description || this.getTypeLabel(item.transactionType)).trim();
    const m = raw.match(/^(.+?)\s*\((.+)\)$/);
    if (!m) return { title: raw, meta: [], breakdown: null };
    const parts = m[2].split(' · ').map((v) => v.trim()).filter(Boolean);
    let breakdown: BreakdownRow[] | null = null;
    const calcIdx = parts.findIndex((v) => / = [\d,]+원$/.test(v));
    if (calcIdx >= 0) {
      breakdown = this.parseCalc(parts[calcIdx]);
      if (breakdown) parts.splice(calcIdx, 1);
    }
    return { title: m[1], meta: parts, breakdown };
  }

  /** "1,000원 − 수수료 32원(3.2%) − 송금 수수료 500원 = 468원" → 표 행 */
  private parseCalc(text: string): BreakdownRow[] | null {
    const [left, total] = text.split(' = ');
    if (!left || !total) return null;
    const terms = left.split(' − ');
    const rows: BreakdownRow[] = [{ label: '정산 금액', value: terms[0].trim() }];
    for (let i = 1; i < terms.length; i += 1) {
      const t = terms[i].trim().match(/^(.+?)\s+([\d,]+원)(?:\(([\d.]+%)\))?$/);
      if (!t) return null;
      rows.push({ label: t[1], value: `−${t[2]}`, note: t[3] });
    }
    rows.push({ label: '실지급액', value: total.trim(), total: true });
    return rows;
  }

  private getTypeLabel(type: string): string {
    const labels: { [key: string]: string } = {
      CHARGE: '캐쉬 충전',
      USE: '캐쉬 사용',
      REFUND: '캐쉬 환불',
      EARN: '캐쉬 적립',
      CANCEL: '사용 취소',
      EXPIRE: '유효기간 만료 소멸',
      TEAM_FEE: '팀 월 회비',
      TEAM_JOIN_FEE: '팀 가입비',
      SETTLEMENT: '팀 정산금 지급',
    };
    return labels[type] || type;
  }

  /**
   * 지갑 잔액과 무관한 기록성 거래 — 팀 월 회비는 캐시가 아니라 카드로 직접 청구되므로
   * 잔액이 변하지 않는다. +/- 를 붙이면 잔액이 바뀐 것처럼 보여 오해를 준다.
   *
   * 가입비(TEAM_JOIN_FEE)는 2026-09부터 캐시 차감이라 여기 해당하지 않음 — USE로 기록되어
   * 정상적으로 '-'(차감)로 표시된다. 이 타입은 그 전에 카드로 결제된 과거 데이터에만 남아있다.
   *
   * 팀 정산금(SETTLEMENT)도 팀 운영자 은행 계좌로 송금된 기록이라 캐시 잔액과 무관하다.
   */
  private isNeutral(item: Transaction): boolean {
    return item.transactionType === 'TEAM_FEE' || item.transactionType === 'TEAM_JOIN_FEE'
      || item.transactionType === 'SETTLEMENT';
  }

  /**
   * 잔액이 줄어드는 거래인지.
   * REFUND는 정반대 두 경우에 쓰이므로 타입만으로 판단하면 안 됨 —
   * 캐시 충전 환불(referenceType='CHARGE_REFUND')은 캐시를 회수하고 카드로 돌려주는 것이라 잔액이
   * 줄고, 매치·게스트 취소 환급은 캐시를 돌려받는 것이라 잔액이 는다.
   */
  private isDecrease(item: Transaction): boolean {
    if (item.transactionType === 'USE' || item.transactionType === 'EXPIRE') return true;
    if (item.transactionType === 'REFUND' && item.referenceType === 'CHARGE_REFUND') return true;
    return false;
  }

  /**
   * 실패한 거래 — 월 회비 자동결제 실패처럼 실제로 돈이 나가지 않은 건도 기록으로 남는다.
   * 표시를 구분하지 않으면 청구되지 않은 금액이 그대로 보여 오해를 준다.
   */
  private isFailed(item: Transaction): boolean {
    return item.status === 'FAILED';
  }

  private getAmountClass(item: Transaction): string {
    if (this.isFailed(item)) return 'failed';
    if (this.isNeutral(item)) return 'neutral';
    return this.isDecrease(item) ? 'negative' : 'positive';
  }

  private getAmountPrefix(item: Transaction): string {
    // 실패 건은 잔액이 변하지 않았으므로 +/- 를 붙이지 않는다
    if (this.isFailed(item) || this.isNeutral(item)) return '';
    return this.isDecrease(item) ? '-' : '+';
  }

  private goToCharge(): void {
    this.$router.push({ name: 'CashCharge' });
  }

  private goToRefund(): void {
    this.$router.push({ name: 'CashRefund' });
  }
}
</script>

<style scoped>
/* Styles are in style.css */
</style>
