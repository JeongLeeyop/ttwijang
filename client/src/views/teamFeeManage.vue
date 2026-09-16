<template>
  <div class="content team-fee-manage-page">
    <div class="header">
      <button class="back-button" @click="goBack">
        <i class="el-icon-arrow-left"></i>
      </button>
      <h1 class="header-title">정기결제 관리</h1>
    </div>

    <div v-if="isLoading" class="loading-container">
      <i class="el-icon-loading"></i>
    </div>

    <div v-else class="form-container">
      <!-- 결제 대기(운영자 승인은 됐지만 가입비/정기결제가 남은 상태) -->
      <template v-if="status.paymentPending">
        <div class="status-card pending">
          <div class="status-title">{{ status.pendingTeamName }} 팀 가입 승인 완료!</div>
          <p class="status-desc">
            아래 결제를 완료해야 가입이 최종 확정됩니다.
          </p>

          <div class="fee-steps">
            <div v-if="status.pendingJoinFee" class="fee-step">
              <div class="fee-step-info">
                <span class="fee-step-label">가입비 (1회)</span>
                <span class="fee-step-amount">{{ formatCurrency(status.pendingJoinFee) }}원</span>
              </div>
              <span v-if="!status.joinFeeRequired" class="fee-step-done">결제완료</span>
              <button
                v-else
                class="fee-step-button"
                :disabled="isPayingJoinFee"
                @click="payJoinFee"
              >
                {{ isPayingJoinFee ? '처리 중...' : '결제하기' }}
              </button>
            </div>

            <div v-if="status.pendingMonthlyFee" class="fee-step">
              <div class="fee-step-info">
                <span class="fee-step-label">월 회비 (정기결제)</span>
                <span class="fee-step-amount">월 {{ formatCurrency(status.pendingMonthlyFee) }}원</span>
              </div>
              <span v-if="!status.monthlyFeeRequired" class="fee-step-done">등록완료</span>
              <!-- 카드는 이미 등록됐고 첫 청구만 남은 경우 — 카드를 또 등록시키지 않고 결제만 재시도 -->
              <button
                v-else-if="status.firstChargePending"
                class="fee-step-button"
                :disabled="isChargingFirst"
                @click="retryFirstCharge"
              >
                {{ isChargingFirst ? '결제 중...' : '첫 회비 결제' }}
              </button>
              <button
                v-else
                class="fee-step-button"
                @click="goRegister(status.pendingTeamUid)"
              >
                카드 등록
              </button>
            </div>
          </div>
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
import $ from 'jquery';
import { UserModule } from '@/store/modules/user';
import { isNativeApp, isIOS, APP_SCHEME } from '@/utils/nativeApp';
import {
  getMyFeeStatus,
  cancelSubscription,
  prepareJoinFeePayment,
  chargeFirstMonth,
  TeamFeeStatusResponse,
} from '@/api/teamFee';

@Component({
  name: 'TeamFeeManage',
})
export default class TeamFeeManage extends Vue {
  private isLoading = true;

  private isCancelling = false;

  private isPayingJoinFee = false;

  private isChargingFirst = false;

  private status: TeamFeeStatusResponse = {
    paymentPending: false,
    pendingTeamUid: null,
    pendingTeamName: null,
    pendingJoinFee: null,
    pendingMonthlyFee: null,
    joinFeeRequired: false,
    monthlyFeeRequired: false,
    firstChargePending: false,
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
    // 가입비 결제 팝업이 닫히면서 이 페이지로 결과를 쿼리로 붙여 돌려보냄
    const { success, message } = this.$route.query;
    if (success === 'true') {
      this.$message.success('가입비 결제가 완료되었습니다.');
    } else if (success === 'false') {
      this.$message.error(decodeURIComponent(String(message || '')) || '가입비 결제에 실패했습니다.');
    }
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

  // go(-1)을 쓰면 안 됨 — 이 화면은 결제 결과 페이지나 카드 등록 화면에서 넘어오는 경우가 많아
  // 히스토리를 되돌리면 결제 흐름 안으로 다시 들어간다. 진입 경로와 무관하게 마이페이지로 보낸다.
  private goBack(): void {
    this.$router.push({ name: 'MyPage' });
  }

  private goRegister(teamUid: string | null): void {
    if (!teamUid) return;
    this.$router.push({ name: 'CardRegister', query: { teamUid } });
  }

  // 카드는 등록됐는데 첫 청구만 실패/미완료인 경우의 재시도.
  // 서버가 이번 달 결제 이력을 보고 중복 청구를 막으므로 여러 번 눌러도 안전하다.
  private async retryFirstCharge(): Promise<void> {
    this.isChargingFirst = true;
    try {
      const res = await chargeFirstMonth();
      if (res.data.success) {
        this.$message.success('첫 회비가 결제되었습니다.');
      } else {
        this.$message.error(res.data.message || '첫 회비 결제에 실패했습니다.');
      }
      await this.loadStatus();
    } catch (error: any) {
      this.$message.error(error?.response?.data?.message || '첫 회비 결제에 실패했습니다.');
    } finally {
      this.isChargingFirst = false;
    }
  }

  // 가입비는 정기결제가 아니라 캐시 충전과 동일한 이니시스 일반결제창(PRO)으로 결제함.
  // INIPayPro_v2.js가 전역 jQuery를 요구하므로 SDK 로드 전에 노출 (cashCharge.vue와 동일한 이유).
  private loadInicisScript(): Promise<void> {
    return new Promise((resolve, reject) => {
      if ((window as any).INIPayPro) {
        resolve();
        return;
      }
      (window as any).$ = $;
      (window as any).jQuery = $;
      const script = document.createElement('script');
      script.src = 'https://paypro.inicis.com/std/payment/js/INIPayPro_v2.js';
      script.charset = 'UTF-8';
      script.onload = () => resolve();
      script.onerror = () => reject(new Error('이니시스 SDK 로드 실패'));
      document.head.appendChild(script);
    });
  }

  private async payJoinFee(): Promise<void> {
    if (!this.status.pendingTeamUid) return;
    this.isPayingJoinFee = true;
    try {
      const res = await prepareJoinFeePayment({ teamUid: this.status.pendingTeamUid });
      await this.loadInicisScript();

      // P_DEVICE_TYPE을 넘기지 않는 이유는 cashCharge.vue 주석 참고 — SDK가 UA로 판별하게 둬야
      // PC에서 모바일 결제창이 떠 카드사 앱카드 인증을 요구하는 2141 오류를 피할 수 있음.
      const obj = {
        ...res.data,
        P_PAY_TYPE: 'CARD',
        P_IDCCODE: 'Y',
        P_UNAME: UserModule.infoName || '구매자',
        P_NOTI: '',
        P_CHARSET: 'UTF-8',
      };

      // iOS 앱카드 결제 후 우리 앱으로 복귀시키기 위한 콜백 스킴 — 네이티브 앱(웹뷰) 안에서 iOS로
      // 결제할 때만 필요(manual.inicis.com/pay/pro.html 웹뷰 연동 참고사항, iOS 전용 요구사항).
      if (isIOS() && isNativeApp()) {
        (obj as any).P_RESERVED = `app_scheme=${APP_SCHEME}://`;
      }

      (window as any).INIPayPro.requestPayment(obj);
    } catch (error: any) {
      const msg = error?.response?.data?.message || error?.message || '가입비 결제 요청에 실패했습니다.';
      this.$message.error(msg);
      this.isPayingJoinFee = false;
    }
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
/* authLayout이 height:100vh + overflow:hidden 이라 페이지가 직접 스크롤 컨테이너가 돼야 함 */
.team-fee-manage-page {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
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

.fee-steps {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 4px;
}

.fee-step {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid #eee;
  border-radius: 10px;
  background: #fafbfc;
}

.fee-step-info {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
}

.fee-step-label {
  font-size: 12px;
  color: #888;
}

.fee-step-amount {
  font-size: 16px;
  font-weight: 700;
  color: #222;
}

.fee-step-button {
  padding: 9px 16px;
  border: none;
  border-radius: 8px;
  background: #061da1;
  color: #fff;
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  white-space: nowrap;
}

.fee-step-button:disabled {
  background: #ccc;
  cursor: not-allowed;
}

.fee-step-done {
  font-size: 13px;
  font-weight: 600;
  color: #2e7d32;
  white-space: nowrap;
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
