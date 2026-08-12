<template>
  <div class="content cash-refund-page">
    <div class="refund-container">
      <!-- Balance Card -->
      <div class="balance-card">
        <div class="balance-label">나의 캐쉬 (포인트)</div>
        <div class="balance-display">
          <span class="balance-value">{{ formatCurrency(currentBalance) }}</span>
          <span class="balance-unit">원</span>
        </div>
      </div>

      <div class="notice-box">
        <i class="el-icon-info"></i>
        <span>충전일로부터 7일 이내의 충전 건에 한해 환불 신청이 가능합니다. 신청 시 원래 결제하신 수단(카드·가상계좌)으로 자동 환불되며, 영업일 기준 1~3일 이내 처리됩니다.</span>
      </div>

      <div class="list-section">
        <div class="list-label">환불 가능한 충전 내역</div>

        <div v-if="isLoading" class="loading-state">
          <i class="el-icon-loading"></i>
          <span>내역을 불러오는 중...</span>
        </div>

        <template v-else-if="eligibleTransactions.length > 0">
          <label
            v-for="item in eligibleTransactions"
            :key="item.uid"
            :class="['charge-item', { selected: isSelected(item.uid) }]"
          >
            <input
              type="checkbox"
              :checked="isSelected(item.uid)"
              @change="toggleSelect(item.uid)"
            />
            <div class="charge-info">
              <span class="charge-date">{{ formatDate(item.createdDate) }} 충전</span>
              <span class="charge-desc">{{ item.description || '캐쉬 충전' }}</span>
            </div>
            <div class="charge-amount">{{ formatCurrency(item.amount) }}원</div>
          </label>
        </template>

        <div v-else class="empty-state">
          <i class="el-icon-document"></i>
          <span>환불 신청이 가능한 충전 내역이 없습니다.</span>
        </div>
      </div>

      <div class="summary-section">
        <div class="summary-row">
          <span>선택한 환불 금액</span>
          <strong>{{ formatCurrency(selectedTotal) }}원</strong>
        </div>
        <div v-if="exceedsBalance" class="summary-warning">
          이미 사용된 캐쉬가 있어 선택하신 금액을 전부 환불할 수 없습니다. 보유 잔액({{ formatCurrency(currentBalance) }}원)을 초과하지 않도록 다시 선택해 주세요.
        </div>
      </div>

      <button
        class="submit-button"
        :disabled="!canSubmit || isSubmitting"
        @click="submitRefund"
      >
        <i v-if="isSubmitting" class="el-icon-loading"></i>
        {{ isSubmitting ? '신청 중...' : '환불 신청하기' }}
      </button>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import {
  getWallet, getTransactions, requestCashRefund, Transaction,
} from '@/api/cash';

const REFUND_ELIGIBLE_DAYS = 7;

@Component({
  name: 'CashRefund',
})
export default class CashRefund extends Vue {
  private currentBalance = 0;

  private eligibleTransactions: Transaction[] = [];

  private selectedUids: string[] = [];

  private isLoading = false;

  private isSubmitting = false;

  get selectedTotal(): number {
    return this.eligibleTransactions
      .filter((t) => this.selectedUids.includes(t.uid))
      .reduce((sum, t) => sum + t.amount, 0);
  }

  get exceedsBalance(): boolean {
    return this.selectedTotal > this.currentBalance;
  }

  get canSubmit(): boolean {
    return this.selectedUids.length > 0 && !this.exceedsBalance;
  }

  async created(): Promise<void> {
    await Promise.all([
      this.loadWallet(),
      this.loadEligibleTransactions(),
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

  private async loadEligibleTransactions(): Promise<void> {
    this.isLoading = true;
    try {
      const response = await getTransactions({ page: 0, size: 100 });
      const all: Transaction[] = Array.isArray(response.data)
        ? response.data
        : (response.data && response.data.content) || [];

      const cutoff = new Date();
      cutoff.setDate(cutoff.getDate() - REFUND_ELIGIBLE_DAYS);

      this.eligibleTransactions = all.filter((t) => (
        t.transactionType === 'CHARGE' && new Date(t.createdDate) >= cutoff
      ));
    } catch (error) {
      console.error('충전 내역 로드 실패:', error);
      this.$message.error('충전 내역을 불러오는데 실패했습니다.');
    } finally {
      this.isLoading = false;
    }
  }

  private isSelected(uid: string): boolean {
    return this.selectedUids.includes(uid);
  }

  private toggleSelect(uid: string): void {
    if (this.isSelected(uid)) {
      this.selectedUids = this.selectedUids.filter((u) => u !== uid);
    } else {
      this.selectedUids = [...this.selectedUids, uid];
    }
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
    return `${year}.${month}.${day}`;
  }

  private async submitRefund(): Promise<void> {
    if (!this.canSubmit) return;

    this.isSubmitting = true;
    try {
      await requestCashRefund({
        transactionUids: this.selectedUids,
        amount: this.selectedTotal,
      });
      this.$message.success('환불 신청이 접수되었습니다.');
      this.$router.push({ name: 'CashHistory' });
    } catch (error) {
      console.error('환불 신청 실패:', error);
      this.$message.error('환불 신청에 실패했습니다. 잠시 후 다시 시도해 주세요.');
    } finally {
      this.isSubmitting = false;
    }
  }
}
</script>

<style scoped>
.cash-refund-page {
  padding: 20px;
}

.refund-container {
  width: 100%;
}

.balance-card {
  background: linear-gradient(135deg, #0a24a0 0%, #1230b8 100%);
  border-radius: 12px;
  padding: 24px 20px;
  color: #fff;
  margin-bottom: 16px;
  box-shadow: 0 4px 16px rgba(10, 36, 160, 0.3);
}

.balance-label {
  font-size: 14px;
  opacity: 0.9;
  font-weight: 500;
  margin-bottom: 8px;
}

.balance-display {
  display: flex;
  align-items: baseline;
  gap: 4px;
}

.balance-value {
  font-size: 32px;
  font-weight: 700;
}

.balance-unit {
  font-size: 14px;
  opacity: 0.8;
}

.notice-box {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  background: #f0f3ff;
  border-radius: 8px;
  padding: 12px 14px;
  margin-bottom: 20px;
  font-size: 12px;
  color: #061da1;
  line-height: 1.6;
}

.notice-box i {
  font-size: 16px;
  margin-top: 1px;
  flex-shrink: 0;
}

.list-section {
  margin-bottom: 20px;
}

.list-label {
  font-size: 15px;
  font-weight: 600;
  color: #1a1a1a;
  margin-bottom: 12px;
}

.charge-item {
  display: flex;
  align-items: center;
  gap: 12px;
  background: #fff;
  border: 1px solid #eee;
  border-radius: 8px;
  padding: 14px 16px;
  margin-bottom: 8px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.charge-item.selected {
  border-color: #061da1;
  background: #f5f7ff;
}

.charge-item input[type="checkbox"] {
  width: 18px;
  height: 18px;
  margin: 0;
  flex-shrink: 0;
  cursor: pointer;
}

.charge-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 3px;
  text-align: left;
}

.charge-date {
  font-size: 12px;
  color: #999;
}

.charge-desc {
  font-size: 14px;
  font-weight: 500;
  color: #1a1a1a;
}

.charge-amount {
  font-size: 15px;
  font-weight: 700;
  color: #0a24a0;
  white-space: nowrap;
}

.loading-state,
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 40px 20px;
  color: #999;
  font-size: 14px;
  background: #fff;
  border-radius: 8px;
}

.loading-state i,
.empty-state i {
  font-size: 32px;
  color: #ccc;
}

.summary-section {
  background: #fafafa;
  border-radius: 8px;
  padding: 14px 16px;
  margin-bottom: 16px;
}

.summary-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 14px;
  color: #333;
}

.summary-row strong {
  font-size: 17px;
  color: #061da1;
}

.summary-warning {
  margin-top: 8px;
  font-size: 12px;
  color: #ff4d4f;
  line-height: 1.5;
}

.submit-button {
  width: 100%;
  padding: 14px;
  border: none;
  border-radius: 8px;
  background: #061da1;
  color: #fff;
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
  transition: background 0.2s ease;
}

.submit-button:disabled {
  background: #ccc;
  cursor: not-allowed;
}

.submit-button:not(:disabled):hover {
  background: #04157a;
}
</style>
