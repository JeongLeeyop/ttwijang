<template>
  <div class="content card-register-page">
    <div class="form-container">
      <h3 class="section-title">{{ teamName }} 팀 가입을 위해<br>정기결제 카드를 등록해주세요</h3>

      <div class="fee-info-box" v-if="!isLoading">
        <div class="fee-info-label">월 회비</div>
        <div class="fee-info-amount">{{ formatCurrency(monthlyFee) }}원</div>
      </div>

      <p class="notice-text">
        카드 등록 시 오늘 날짜로 첫 회비가 즉시 결제되며, 이후 매월 같은 날짜에 등록하신 카드로
        자동 청구됩니다.
      </p>

      <button
        class="submit-button"
        :disabled="isLoading || isRegistering"
        @click="handleRegisterCard"
      >
        <i v-if="isRegistering" class="el-icon-loading"></i>
        {{ isRegistering ? '처리 중...' : '카드 등록하기' }}
      </button>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import { prepareBillingAuth } from '@/api/teamFee';

const BILLKEY_ISSUE_URL = 'https://inilitepay.inicis.com/pay/card/billing';

@Component({
  name: 'CardRegister',
})
export default class CardRegister extends Vue {
  private teamUid = '';

  private teamName = '';

  private monthlyFee = 0;

  private isLoading = true;

  private isRegistering = false;

  async created(): Promise<void> {
    this.teamUid = String(this.$route.query.teamUid || '');
    if (!this.teamUid) {
      this.$message.error('잘못된 접근입니다.');
      this.$router.back();
      return;
    }
    await this.loadPrepare();
  }

  private prepared: any = null;

  private async loadPrepare(): Promise<void> {
    this.isLoading = true;
    try {
      const res = await prepareBillingAuth({ teamUid: this.teamUid });
      this.prepared = res.data;
      this.teamName = res.data.teamName;
      this.monthlyFee = res.data.monthlyFee;
    } catch (error: any) {
      const msg = error?.response?.data?.message || '팀 정보를 불러오지 못했습니다.';
      this.$message.error(msg);
      this.$router.back();
    } finally {
      this.isLoading = false;
    }
  }

  private formatCurrency(value: number): string {
    return value.toLocaleString('ko-KR');
  }

  // 이니시스 이니라이트페이 빌링은 JS SDK/팝업이 아니라 hidden form을 풀페이지로 submit하는 방식
  // (공식 데모 demo/정기결제/INIbill_mo_req_new.jsp의 on_pay() 패턴과 동일)
  private handleRegisterCard(): void {
    if (!this.prepared) return;
    this.isRegistering = true;

    const fields: Record<string, string> = {
      mid: this.prepared.mid,
      orderId: this.prepared.orderId,
      price: this.prepared.price,
      goodName: this.prepared.goodName,
      buyerName: this.prepared.buyerName,
      buyerEmail: this.prepared.buyerEmail,
      buyerTel: this.prepared.buyerTel,
      merchantRedirectData: this.prepared.merchantRedirectData,
      returnUrl: this.prepared.returnUrl,
      timestamp: this.prepared.timestamp,
      clientIp: this.prepared.clientIp,
      url: this.prepared.url,
      hashData: this.prepared.hashData,
      // 제공기간. 공식 데모(INIbill_mo_req_new.jsp)는 이 값을 &quot;로 이스케이프하지만, 그건 JSP가
      // 값을 HTML 속성 안에 넣기 때문이고 브라우저가 파싱하며 되돌려서 실제 전송값은 평문 JSON이다.
      // 여기는 input.value에 직접 대입(HTML 파싱 없음)하므로 서버가 준 JSON을 그대로 넣어야 한다.
      customData: this.prepared.customData,
    };

    const form = document.createElement('form');
    form.method = 'post';
    form.action = BILLKEY_ISSUE_URL;
    form.acceptCharset = 'utf-8';

    Object.keys(fields).forEach((key) => {
      const input = document.createElement('input');
      input.type = 'hidden';
      input.name = key;
      input.value = fields[key] || '';
      form.appendChild(input);
    });

    document.body.appendChild(form);
    form.submit();
  }
}
</script>

<style scoped>
.card-register-page {
  padding: 20px;
}

.section-title {
  font-size: 20px;
  font-weight: 700;
  color: #1a1a1a;
  line-height: 1.5;
  margin: 8px 0 24px;
}

.fee-info-box {
  background: linear-gradient(135deg, #0a24a0 0%, #1230b8 100%);
  border-radius: 12px;
  padding: 20px;
  color: #fff;
  margin-bottom: 20px;
  text-align: center;
}

.fee-info-label {
  font-size: 16px;
  opacity: 0.85;
  margin-bottom: 6px;
}

.fee-info-amount {
  font-size: 28px;
  font-weight: 700;
}

.notice-text {
  font-size: 15px;
  color: #888;
  line-height: 1.7;
  background: #f7f8fa;
  border-radius: 8px;
  padding: 12px 14px;
  margin-bottom: 28px;
}

.submit-button {
  width: 100%;
  padding: 14px;
  border: none;
  border-radius: 8px;
  background: #061da1;
  color: #fff;
  font-size: 18px;
  font-weight: 700;
  cursor: pointer;
}

.submit-button:disabled {
  background: #ccc;
  cursor: not-allowed;
}
</style>
