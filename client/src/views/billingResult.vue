<template>
  <div class="content billing-result-page">
    <div class="result-container">
      <template v-if="isLoading">
        <div class="result-icon loading">
          <i class="el-icon-loading"></i>
        </div>
        <h2 class="result-title">카드 등록 처리 중...</h2>
      </template>
      <template v-else-if="isSuccess">
        <div class="result-icon success">
          <i class="el-icon-circle-check"></i>
        </div>
        <h2 class="result-title">카드 등록 완료!</h2>
        <p class="result-message">
          <strong>{{ formatCurrency(amount) }}원</strong>이 결제되었고, 가입 신청이 완료되었습니다.<br>
          팀 운영자 승인 후 팀원으로 활동하실 수 있습니다.
        </p>
      </template>
      <template v-else>
        <div class="result-icon fail">
          <i class="el-icon-circle-close"></i>
        </div>
        <h2 class="result-title">카드 등록 실패</h2>
        <p class="result-message">{{ message || '카드 등록 처리 중 오류가 발생했습니다.' }}</p>
      </template>

      <div v-if="!isLoading" class="result-actions">
        <button class="submit-button" @click="$router.push('/mypage')">
          마이페이지로
        </button>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import { confirmBillingAuth } from '@/api/teamFee';

@Component({
  name: 'BillingResult',
})
export default class BillingResult extends Vue {
  private isLoading = true;

  private isSuccess = false;

  private amount = 0;

  private message = '';

  async created(): Promise<void> {
    const teamUid = String(this.$route.query.teamUid || '');
    const authKey = String(this.$route.query.authKey || '');
    const customerKey = String(this.$route.query.customerKey || '');
    const failed = this.$route.query.fail === 'true';

    if (failed || !teamUid || !authKey || !customerKey) {
      this.isSuccess = false;
      this.message = decodeURIComponent(String(this.$route.query.message || ''))
        || '카드 등록이 취소되었거나 실패했습니다.';
      this.isLoading = false;
      return;
    }

    try {
      const res = await confirmBillingAuth({ authKey, customerKey, teamUid });
      this.isSuccess = true;
      this.amount = res.data.amount;
    } catch (error: any) {
      this.isSuccess = false;
      this.message = error?.response?.data?.message || '카드 등록 처리 중 오류가 발생했습니다.';
    } finally {
      this.isLoading = false;
    }
  }

  private formatCurrency(value: number): string {
    return value.toLocaleString('ko-KR');
  }
}
</script>

<style scoped>
.billing-result-page {
  padding: 40px 20px;
  text-align: center;
}

.result-icon {
  font-size: 56px;
  margin-bottom: 20px;
}

.result-icon.success {
  color: #061da1;
}

.result-icon.fail {
  color: #ff4d4f;
}

.result-icon.loading {
  color: #999;
}

.result-title {
  font-size: 19px;
  font-weight: 700;
  color: #1a1a1a;
  margin-bottom: 12px;
}

.result-message {
  font-size: 14px;
  color: #666;
  line-height: 1.7;
  margin-bottom: 32px;
}

.result-actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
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
}
</style>
