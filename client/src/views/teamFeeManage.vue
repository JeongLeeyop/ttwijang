<template>
  <div class="content team-fee-manage-page">
    <div class="header">
      <button class="back-button" @click="$router.go(-1)">
        <i class="el-icon-arrow-left"></i>
      </button>
      <h1 class="header-title">정기결제 관리</h1>
    </div>

    <div v-if="isLoading" class="loading-container">
      <i class="el-icon-loading"></i>
    </div>

    <div v-else class="form-container">
      <!-- 정기결제 등록 대기(운영자 승인은 됐지만 결제 전) -->
      <template v-if="status.paymentPending">
        <div class="status-card pending">
          <div class="status-title">{{ status.pendingTeamName }} 팀 가입 승인 완료!</div>
          <p class="status-desc">
            정기결제 등록을 완료해야 가입이 최종 확정됩니다.
          </p>
          <div class="fee-amount">월 {{ formatCurrency(status.pendingMonthlyFee) }}원</div>
          <button class="primary-button" @click="goRegister(status.pendingTeamUid)">
            정기결제 등록하고 가입 완료하기
          </button>
        </div>
      </template>

      <!-- 활성 구독 -->
      <template v-else-if="status.subscriptionStatus === 'ACTIVE'">
        <div class="status-card active">
          <div class="status-title">{{ status.teamName }} 정기결제 진행 중</div>
          <div class="fee-amount">월 {{ formatCurrency(status.monthlyFee) }}원</div>
          <div class="card-info" v-if="status.cardCompany || status.cardNumberMasked">
            <span>{{ status.cardCompany }}</span>
            <span v-if="status.cardNumberMasked">{{ status.cardNumberMasked }}</span>
          </div>
          <div class="billing-day" v-if="status.billingDay">매월 {{ status.billingDay }}일 자동결제</div>
          <button class="secondary-button" :disabled="isCancelling" @click="handleCancel">
            {{ isCancelling ? '처리 중...' : '정기결제 해지' }}
          </button>
        </div>
      </template>

      <!-- 해지된 구독 -->
      <template v-else-if="status.subscriptionStatus === 'CANCELLED'">
        <div class="status-card cancelled">
          <div class="status-title">{{ status.teamName }} 정기결제 해지됨</div>
          <p class="status-desc">다음 청구부터 자동결제되지 않습니다.</p>
          <div class="fee-amount">월 {{ formatCurrency(status.monthlyFee) }}원</div>
          <button class="primary-button" @click="goRegister(status.teamUid)">
            정기결제 다시 등록하기
          </button>
        </div>
      </template>

      <template v-else>
        <div class="empty-state">
          정기결제 내역이 없습니다.
        </div>
      </template>

      <!-- 최근 결제 내역 -->
      <div v-if="status.recentPayments && status.recentPayments.length > 0" class="history-section">
        <label class="section-label">최근 결제 내역</label>
        <div v-for="item in status.recentPayments" :key="item.period" class="history-item">
          <div class="history-period">{{ item.period }}</div>
          <div class="history-amount">{{ formatCurrency(item.amount) }}원</div>
          <div :class="['history-status', item.status === 'PAID' ? 'paid' : 'failed']">
            {{ item.status === 'PAID' ? '결제완료' : '결제실패' }}
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import { getMyFeeStatus, cancelSubscription, TeamFeeStatusResponse } from '@/api/teamFee';

@Component({
  name: 'TeamFeeManage',
})
export default class TeamFeeManage extends Vue {
  private isLoading = true;

  private isCancelling = false;

  private status: TeamFeeStatusResponse = {
    paymentPending: false,
    pendingTeamUid: null,
    pendingTeamName: null,
    pendingMonthlyFee: null,
    teamUid: null,
    subscriptionStatus: null,
    teamName: null,
    monthlyFee: null,
    cardCompany: null,
    cardNumberMasked: null,
    billingDay: null,
    subscribedDate: null,
    recentPayments: null,
  };

  async created(): Promise<void> {
    await this.loadStatus();
  }

  private async loadStatus(): Promise<void> {
    this.isLoading = true;
    try {
      const res = await getMyFeeStatus();
      this.status = res.data;
    } catch (error: any) {
      this.$message.error('정기결제 정보를 불러오지 못했습니다.');
    } finally {
      this.isLoading = false;
    }
  }

  private formatCurrency(value: number | null): string {
    return (value || 0).toLocaleString('ko-KR');
  }

  private goRegister(teamUid: string | null): void {
    if (!teamUid) return;
    this.$router.push({ name: 'CardRegister', query: { teamUid } });
  }

  private handleCancel(): void {
    this.$confirm(
      '정기결제를 해지하시겠습니까? 해지해도 팀에서 바로 제외되지는 않습니다. 다음 청구부터 자동결제만 중단됩니다.',
      '정기결제 해지',
      {
        confirmButtonText: '해지',
        cancelButtonText: '취소',
        type: 'warning',
      },
    ).then(async () => {
      this.isCancelling = true;
      try {
        await cancelSubscription();
        this.$message.success('정기결제가 해지되었습니다.');
        await this.loadStatus();
      } catch (error: any) {
        const msg = error?.response?.data?.message || '정기결제 해지에 실패했습니다.';
        this.$message.error(msg);
      } finally {
        this.isCancelling = false;
      }
    }).catch(() => { /* 취소 */ });
  }
}
</script>

<style scoped>
.team-fee-manage-page {
  min-height: 100vh;
  background: #f5f6fa;
}

.header {
  display: flex;
  align-items: center;
  padding: 12px 16px;
  background: #fff;
  border-bottom: 1px solid #eee;
  gap: 12px;
}

.back-button {
  background: none;
  border: none;
  font-size: 22px;
  color: #333;
  cursor: pointer;
  padding: 4px;
}

.header-title {
  font-size: 17px;
  font-weight: 700;
  color: #222;
  margin: 0;
}

.loading-container {
  display: flex;
  justify-content: center;
  padding: 60px 0;
  font-size: 24px;
  color: #999;
}

.form-container {
  max-width: 500px;
  margin: 0 auto;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.status-card {
  background: #fff;
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
  text-align: center;
}

.status-title {
  font-size: 16px;
  font-weight: 700;
  color: #222;
  margin-bottom: 6px;
}

.status-desc {
  font-size: 13px;
  color: #888;
  margin: 0 0 12px;
  line-height: 1.6;
}

.fee-amount {
  font-size: 24px;
  font-weight: 800;
  color: #061da1;
  margin-bottom: 12px;
}

.card-info {
  display: flex;
  justify-content: center;
  gap: 8px;
  font-size: 13px;
  color: #555;
  margin-bottom: 6px;
}

.billing-day {
  font-size: 12px;
  color: #999;
  margin-bottom: 16px;
}

.primary-button, .secondary-button {
  width: 100%;
  padding: 14px;
  border: none;
  border-radius: 8px;
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
  margin-top: 8px;
}

.primary-button {
  background: #061da1;
  color: #fff;
}

.secondary-button {
  background: #fff;
  color: #ff4d4f;
  border: 1px solid #ff4d4f;
}

.secondary-button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.empty-state {
  background: #fff;
  border-radius: 12px;
  padding: 40px 20px;
  text-align: center;
  color: #999;
  font-size: 14px;
}

.history-section {
  background: #fff;
  border-radius: 12px;
  padding: 16px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.section-label {
  display: block;
  font-size: 13px;
  font-weight: 600;
  color: #555;
  margin-bottom: 10px;
}

.history-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
  border-top: 1px solid #f0f0f0;
  font-size: 13px;
}

.history-item:first-of-type {
  border-top: none;
}

.history-period {
  color: #888;
}

.history-amount {
  font-weight: 600;
  color: #222;
}

.history-status.paid {
  color: #2e7d32;
}

.history-status.failed {
  color: #c62828;
}
</style>
