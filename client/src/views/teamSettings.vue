<template>
  <div class="team-settings-page">
    <!-- Header -->
    <div class="header">
      <button class="back-button" @click="goBack">
        <i class="el-icon-arrow-left"></i>
      </button>
    </div>

    <!-- Content -->
    <div class="content">
      <div class="form-container">
        <!-- Team Info Header -->
        <div class="team-info-header">
          <div class="team-logo-wrap">
            <img
              :src="(teamInfo.logoUrl || defaultLogo) | thumb"
              :alt="teamInfo.name"
              class="team-logo-img"
            >
          </div>
          <div class="team-name-text">{{ teamInfo.name || '팀 이름' }}</div>
        </div>

        <!-- Menu List -->
        <div class="settings-menu-list">
          <!-- 프로필 수정 -->
          <div class="settings-menu-item" @click="goToProfileEdit">
            <span class="menu-label">프로필 수정</span>
            <i class="el-icon-arrow-right menu-arrow"></i>
          </div>

          <!-- 가입 승인 대기 -->
          <div class="settings-menu-item" @click="goToPendingManage">
            <div class="menu-label-row">
              <span class="menu-label">가입 승인 대기<span v-if="pendingCount > 0" class="pending-badge">{{ pendingCount }}</span></span>
              <i class="el-icon-arrow-right menu-arrow"></i>
            </div>
          </div>

          <!-- 탈퇴 신청 관리 -->
          <div class="settings-menu-item" @click="goToLeaveManage">
            <div class="menu-label-row">
              <span class="menu-label">탈퇴 신청 관리<span v-if="leaveCount > 0" class="pending-badge leave-badge">{{ leaveCount }}</span></span>
              <i class="el-icon-arrow-right menu-arrow"></i>
            </div>
          </div>

          <!-- 회비·회원 관리 -->
          <div class="settings-menu-item" @click="goToMemberFee">
            <div class="menu-label-row">
              <span class="menu-label">회비·회원 관리</span>
              <i class="el-icon-arrow-right menu-arrow"></i>
            </div>
          </div>

          <!-- 지급 계좌 (정산금 받을 운영자 본인 계좌) -->
          <div class="settings-menu-item" @click="openBankDialog">
            <div class="menu-label-row">
              <span class="menu-label">
                지급 계좌
                <span v-if="payoutAccount && payoutAccount.saved" class="bank-summary">
                  · {{ bankLabel(payoutAccount.bankCode) }} {{ payoutAccount.accountNo }}
                </span>
                <span v-if="payoutAccount" :class="['payout-status', `payout-status--${payoutStatusKey}`]">{{ payoutStatusLabel }}</span>
              </span>
              <span class="menu-tag tag-info" @click.stop="openBankDialog">{{ payoutAccount && payoutAccount.saved ? '정보수정' : '등록' }}</span>
            </div>
          </div>

          <!-- 팀 운영자 위임 -->
          <div class="settings-menu-item" @click="openDelegateDialog">
            <div class="menu-label-row">
              <span class="menu-label">팀 운영자 위임</span>
              <span class="menu-tag tag-select" @click.stop="openDelegateDialog">위임자 선택</span>
            </div>
          </div>
        </div>

        <!-- 지급 계좌 등록 다이얼로그 -->
        <el-dialog title="지급 계좌 등록" :visible.sync="bankDialogVisible" width="340px" :append-to-body="true">
          <p class="bank-desc">
            팀 정산금(매치 참가비·회비·가입비·광고비)을 받을 계좌입니다.
            저장하면 KG이니시스 지급대행에 바로 등록됩니다. 본인 확인 정보는 <b>운영자 본인</b> 것으로 입력해주세요.
          </p>
          <div
            v-if="payoutAccount && payoutAccount.status && payoutAccount.status !== 'REGISTERED' && payoutAccount.resultMsg"
            class="bank-error"
          >
            {{ payoutAccount.resultMsg }}
          </div>
          <el-form :model="bankForm" label-position="top" size="small">
            <el-form-item label="은행" required>
              <el-select v-model="bankForm.bankCode" filterable placeholder="은행 선택" style="width:100%">
                <el-option v-for="b in banks" :key="b.code" :label="b.name" :value="b.code" />
              </el-select>
            </el-form-item>
            <el-form-item label="계좌번호" required>
              <el-input v-model="bankForm.accountNo" inputmode="numeric" placeholder="숫자만 입력" maxlength="20" />
            </el-form-item>
            <el-form-item label="예금주" required>
              <el-input v-model="bankForm.accountHolder" placeholder="통장에 표시된 이름 그대로" maxlength="20" />
            </el-form-item>
            <el-form-item label="생년월일" required>
              <el-input v-model="bankForm.birthDate" inputmode="numeric" placeholder="예) 19900101" maxlength="8" />
            </el-form-item>
            <el-form-item label="휴대전화번호" required>
              <el-input v-model="bankForm.phone" inputmode="numeric" placeholder="숫자만 입력" maxlength="11" />
            </el-form-item>
            <el-form-item label="이메일" required>
              <el-input v-model="bankForm.email" type="email" placeholder="example@email.com" />
            </el-form-item>
          </el-form>
          <p class="bank-hint">생년월일·연락처는 지급대행사 본인 확인(자금세탁방지)에만 사용됩니다.</p>
          <span slot="footer">
            <el-button size="small" @click="bankDialogVisible = false">취소</el-button>
            <el-button size="small" type="primary" :loading="bankSaving" @click="saveBankInfo">저장</el-button>
          </span>
        </el-dialog>

        <!-- 운영자 위임 다이얼로그 -->
        <el-dialog
          title="팀 운영자 위임"
          :visible.sync="delegateDialogVisible"
          width="360px"
          :append-to-body="true"
          @close="onDelegateDialogClose"
        >
          <!-- 멤버 선택 단계 -->
          <div v-if="!selectedMember">
            <p class="delegate-desc">위임할 팀원을 선택하세요.<br>위임 후 운영자 권한이 이전됩니다.</p>
            <div v-if="membersLoading" class="delegate-loading">
              <i class="el-icon-loading"></i> 불러오는 중...
            </div>
            <div v-else-if="delegatableMembers.length === 0" class="delegate-empty">
              위임 가능한 팀원이 없습니다.
            </div>
            <div v-else class="member-list">
              <div
                v-for="m in delegatableMembers"
                :key="m.userUid"
                class="member-item"
                @click="selectMember(m)"
              >
                <div class="member-avatar">{{ (m.userName || '?').charAt(0) }}</div>
                <div class="member-info">
                  <span class="member-name">{{ m.userName || '이름 없음' }}</span>
                  <span v-if="m.position" class="member-position">{{ m.position }}</span>
                </div>
                <span class="member-select-btn">선택</span>
              </div>
            </div>
          </div>

          <!-- 확인 단계 -->
          <div v-else class="confirm-step">
            <div class="confirm-icon">
              <i class="el-icon-warning-outline"></i>
            </div>
            <p class="confirm-msg">
              <strong>{{ selectedMember.userName }}</strong> 님에게<br>
              운영자 권한을 위임하시겠습니까?
            </p>
            <p class="confirm-warn">위임 후 회원으로 전환되며, 다시 되돌릴 수 없습니다.</p>
          </div>

          <span slot="footer">
            <template v-if="!selectedMember">
              <el-button size="small" @click="delegateDialogVisible = false">취소</el-button>
            </template>
            <template v-else>
              <el-button size="small" @click="selectedMember = null">이전</el-button>
              <el-button
                size="small"
                type="danger"
                :loading="delegating"
                @click="confirmDelegate"
              >위임하기</el-button>
            </template>
          </span>
        </el-dialog>

        <!-- 팀 삭제하기 -->
        <div class="danger-section">
          <span class="danger-link" @click="openDeleteDialog">팀 삭제하기</span>
        </div>

        <!-- 팀 삭제 요청 다이얼로그 -->
        <el-dialog
          title="팀 삭제 요청"
          :visible.sync="deleteDialogVisible"
          width="360px"
          :append-to-body="true"
        >
          <div class="confirm-step">
            <div class="confirm-icon" style="color:#ff4757">
              <i class="el-icon-delete"></i>
            </div>
            <p class="confirm-msg">
              <strong>{{ teamInfo.name }}</strong> 팀 삭제를<br>
              최고관리자에게 요청하시겠습니까?
            </p>
            <p class="confirm-warn">
              관리자 검토 후 승인 시 팀이 영구 삭제됩니다.<br>
              삭제 전까지는 팀 활동이 정상 유지됩니다.
            </p>
          </div>
          <span slot="footer">
            <el-button size="small" @click="deleteDialogVisible = false">취소</el-button>
            <el-button
              size="small"
              type="danger"
              :loading="deleteRequesting"
              @click="confirmDeleteRequest"
            >삭제 요청</el-button>
          </span>
        </el-dialog>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import {
  getTeamDetail,
  getMyTeams,
  getPendingRequests,
  getPendingLeaveRequests,
  getTeamMembers,
  delegateOwner,
  checkTeamDeleteEligibility,
  requestDeleteTeam,
  getTeamPayoutAccount,
  saveTeamPayoutAccount,
  PayoutAccount,
} from '@/api/team';
import { getUserInfo } from '@/api/user';
import { BANKS, bankName, guessBankCode } from '@/utils/banks';

@Component
export default class TeamSettings extends Vue {
  private teamUid = ''

  private teamInfo: any = {}

  private pendingCount = 0

  private leaveCount = 0

  private bankDialogVisible = false

  private bankSaving = false

  private bankForm = {
    bankCode: '', accountNo: '', accountHolder: '', birthDate: '', phone: '', email: '',
  }

  private banks = BANKS

  private payoutAccount: PayoutAccount | null = null

  get payoutStatusKey(): string {
    const a = this.payoutAccount;
    if (!a || !a.saved) return 'none';
    if (a.status === 'REGISTERED') return 'ok';
    if (a.status === 'FAILED') return 'fail';
    return 'wait';
  }

  get payoutStatusLabel(): string {
    return {
      none: '미등록', ok: '등록 완료', fail: '등록 실패', wait: '확인 중',
    }[this.payoutStatusKey] || '';
  }

  private bankLabel(code?: string | null): string {
    return bankName(code);
  }

  private delegateDialogVisible = false

  private membersLoading = false

  private members: any[] = []

  private selectedMember: any = null

  private delegating = false

  private deleteDialogVisible = false

  private deleteRequesting = false

  get defaultLogo(): string {
    return 'https://ui-avatars.com/api/?name=T&background=061da1&color=fff&size=60';
  }

  get delegatableMembers(): any[] {
    return this.members.filter((m) => m.userUid !== this.teamInfo.ownerUid);
  }

  async created(): Promise<void> {
    this.teamUid = (this.$route.query.teamUid as string) || '';
    if (!this.teamUid) {
      try {
        const res = await getMyTeams();
        const team = Array.isArray(res.data) ? res.data[0] : res.data;
        if (team && team.uid) {
          this.teamUid = team.uid;
        }
      } catch (e) {
        console.warn('내 팀 조회 실패:', e);
      }
    }
    if (this.teamUid) {
      await this.loadTeamInfo();
      // 운영자 전용 화면 — 주소로 직접 들어온 팀원에게 위임·삭제·지급 계좌 메뉴가 그대로 보였다(2026-12-06, 서버는 거절)
      if (!(await this.isCurrentUserOwner())) {
        this.$message.warning('팀 운영자만 이용할 수 있습니다.');
        const code = this.teamInfo && this.teamInfo.teamCode;
        this.$router.replace(code ? `/team/${code}` : '/team').catch(() => undefined);
        return;
      }
      await Promise.all([this.loadPendingCount(), this.loadLeaveCount(), this.loadPayoutAccount()]);
    }
  }

  private async isCurrentUserOwner(): Promise<boolean> {
    if (!this.teamInfo || !this.teamInfo.ownerUid) return false;
    try {
      const res = await getUserInfo();
      return !!res.data && res.data.uid === this.teamInfo.ownerUid;
    } catch (e) {
      return false;
    }
  }

  private async loadTeamInfo(): Promise<void> {
    try {
      const res = await getTeamDetail(this.teamUid);
      this.teamInfo = res.data || {};
    } catch (error) {
      console.error('팀 정보 로드 실패:', error);
    }
  }

  private async loadPendingCount(): Promise<void> {
    try {
      const res = await getPendingRequests(this.teamUid);
      const list = res.data;
      this.pendingCount = Array.isArray(list) ? list.length : 0;
    } catch (error) {
      console.warn('대기 목록 조회 실패:', error);
    }
  }

  private async loadLeaveCount(): Promise<void> {
    try {
      const res = await getPendingLeaveRequests(this.teamUid);
      const list = res.data;
      this.leaveCount = Array.isArray(list) ? list.length : 0;
    } catch (error) {
      console.warn('탈퇴 신청 목록 조회 실패:', error);
    }
  }

  private goBack(): void {
    this.$router.go(-1);
  }

  private goToProfileEdit(): void {
    this.$router.push({
      path: '/team-profile-edit',
      query: { teamUid: this.teamUid },
    });
  }

  private goToPendingManage(): void {
    this.$router.push({
      path: '/pending-manage',
      query: { teamUid: this.teamUid },
    });
  }

  private goToMemberFee(): void {
    this.$router.push({
      path: '/team-member-fee',
      query: { teamUid: this.teamUid },
    });
  }

  private goToLeaveManage(): void {
    this.$router.push({
      path: '/pending-manage',
      query: { teamUid: this.teamUid, section: 'leave' },
    });
  }

  private async loadPayoutAccount(): Promise<void> {
    try {
      const res = await getTeamPayoutAccount(this.teamUid);
      this.payoutAccount = res.data || null;
    } catch (e) {
      // 운영자가 아니면 403/500 — 메뉴는 그대로 두고 상태만 숨긴다
      this.payoutAccount = null;
    }
  }

  private async openBankDialog(): Promise<void> {
    if (!this.payoutAccount) await this.loadPayoutAccount();
    const a: any = this.payoutAccount || {};
    this.bankForm = {
      // 처음 등록이면 팀 생성 때 적은 환불 계좌(은행명 자유 입력)로 은행을 추정해 채운다
      bankCode: a.bankCode || guessBankCode(a.teamRefundBankName || this.teamInfo.refundBankName),
      accountNo: a.accountNo || (this.teamInfo.refundBankAccount || '').replace(/[^0-9]/g, ''),
      accountHolder: a.accountHolder || '',
      birthDate: a.birthDate || '',
      phone: a.phone || '',
      email: a.email || '',
    };
    this.bankDialogVisible = true;
  }

  private async saveBankInfo(): Promise<void> {
    const f = this.bankForm;
    const req = {
      bankCode: f.bankCode,
      accountNo: f.accountNo.replace(/[^0-9]/g, ''),
      accountHolder: f.accountHolder.trim(),
      birthDate: f.birthDate.replace(/[^0-9]/g, ''),
      phone: f.phone.replace(/[^0-9]/g, ''),
      email: f.email.trim(),
    };
    if (!req.bankCode) { this.$message.warning('은행을 선택해주세요.'); return; }
    if (!req.accountNo) { this.$message.warning('계좌번호를 입력해주세요.'); return; }
    if (!req.accountHolder) { this.$message.warning('예금주를 입력해주세요.'); return; }
    if (req.birthDate.length !== 8) { this.$message.warning('생년월일 8자리를 입력해주세요. (예: 19900101)'); return; }
    if (!req.phone) { this.$message.warning('휴대전화번호를 입력해주세요.'); return; }
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(req.email)) { this.$message.warning('이메일 형식을 확인해주세요.'); return; }

    // 예금주가 운영자와 다르면 정산금이 다른 사람 계좌로 송금된다는 것을 한 번 더 확인
    const ownerName = (this.payoutAccount && this.payoutAccount.ownerName) || '';
    if (ownerName && ownerName.replace(/\s/g, '') !== req.accountHolder.replace(/\s/g, '')) {
      try {
        await this.$confirm(
          `예금주(${req.accountHolder})가 운영자(${ownerName})와 다릅니다. 팀 정산금이 이 계좌로 송금됩니다. 등록할까요?`,
          '예금주 확인',
          { confirmButtonText: '등록', cancelButtonText: '취소', type: 'warning' },
        );
      } catch (e) {
        return;
      }
    }

    this.bankSaving = true;
    try {
      const res = await saveTeamPayoutAccount(this.teamUid, req);
      this.payoutAccount = res.data;
      this.teamInfo.refundBankName = res.data.teamRefundBankName;
      this.teamInfo.refundBankAccount = res.data.teamRefundBankAccount;
      if (res.data.status === 'REGISTERED') {
        this.bankDialogVisible = false;
        this.$message.success('지급 계좌가 등록되었습니다.');
      } else {
        // 저장은 됐지만 이니시스 등록 실패 — 다이얼로그에 사유 표시
        this.$message.error(`지급 계좌 등록에 실패했습니다${res.data.resultMsg ? `: ${res.data.resultMsg}` : ''}`);
      }
    } catch (e: any) {
      this.$message.error(e?.response?.data?.message || '저장에 실패했습니다.');
    } finally {
      this.bankSaving = false;
    }
  }

  private async openDelegateDialog(): Promise<void> {
    this.selectedMember = null;
    this.members = [];
    this.delegateDialogVisible = true;
    this.membersLoading = true;
    try {
      const res = await getTeamMembers(this.teamUid);
      this.members = Array.isArray(res.data) ? res.data : [];
    } catch (e) {
      this.$message.error('팀원 목록 조회에 실패했습니다.');
      this.delegateDialogVisible = false;
    } finally {
      this.membersLoading = false;
    }
  }

  private selectMember(member: any): void {
    this.selectedMember = member;
  }

  // 연타 방지(2026-12-04) — 진행 중에 다시 누르면 무시. 예전엔 빠르게 두 번 누르면 같은 요청이 두 번 나갔다
  private confirmDelegateBusy = false;

  private async confirmDelegate(): Promise<void> {
    if (this.confirmDelegateBusy) return;
    this.confirmDelegateBusy = true;
    try {
      await this.confirmDelegateOnce();
    } finally {
      this.confirmDelegateBusy = false;
    }
  }

  private async confirmDelegateOnce(): Promise<void> {
    if (!this.selectedMember) return;
    this.delegating = true;
    try {
      await delegateOwner(this.teamUid, this.selectedMember.userUid);
      this.$message.success(`${this.selectedMember.userName} 님에게 운영자 권한이 위임되었습니다.`);
      this.delegateDialogVisible = false;
      this.$router.push('/');
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '위임에 실패했습니다.');
    } finally {
      this.delegating = false;
    }
  }

  private onDelegateDialogClose(): void {
    this.selectedMember = null;
    this.members = [];
  }

  private async openDeleteDialog(): Promise<void> {
    try {
      const res = await checkTeamDeleteEligibility(this.teamUid);
      const eligibility = res.data;
      if (!eligibility.canDelete) {
        const reasons: string[] = [];
        if (eligibility.hasActiveMatches) reasons.push('진행 중인 팀 매치(모집중·매칭완료·경기중)가 있습니다.');
        if (eligibility.hasActiveGuestRecruitments) reasons.push('진행 중인 게스트 모집이 있습니다.');
        this.$message({
          type: 'warning',
          message: `팀 삭제를 요청하려면 모든 진행 중인 매치와 게스트 모집을 먼저 취소해주세요.\n\n${reasons.join('\n')}`,
          duration: 5000,
          showClose: true,
        });
        return;
      }
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '삭제 가능 여부를 확인하지 못했습니다.');
      return;
    }
    this.deleteDialogVisible = true;
  }

  private async confirmDeleteRequest(): Promise<void> {
    this.deleteRequesting = true;
    try {
      await requestDeleteTeam(this.teamUid);
      this.$message.success('삭제 요청이 접수되었습니다. 관리자 검토 후 처리됩니다.');
      this.deleteDialogVisible = false;
      this.$router.push('/');
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '삭제 요청에 실패했습니다.');
    } finally {
      this.deleteRequesting = false;
    }
  }

  private showPreparing(): void {
    this.$message.info('준비 중인 기능입니다.');
  }
}
</script>

<style scoped>
.team-settings-page {
  /* authLayout(height:100vh, overflow:hidden) 안에서 직접 스크롤 — 예전엔 화면 아래가 잘려 스크롤이 안 됐다(2026-12-04) */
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
}

.back-button {
  background: none;
  border: none;
  font-size: 24px;
  color: #333;
  cursor: pointer;
  padding: 4px;
}

.content {
  padding: 16px;
}

.form-container {
  max-width: 500px;
  margin: 0 auto;
}

/* Team Info Header */
.team-info-header {
  display: flex;
  align-items: center;
  gap: 14px;
  background: #fff;
  border-radius: 12px;
  padding: 20px 16px;
  margin-bottom: 16px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.team-logo-wrap {
  width: 50px;
  height: 50px;
  border-radius: 50%;
  overflow: hidden;
  flex-shrink: 0;
  border: 2px solid #eee;
}

.team-logo-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.team-name-text {
  font-size: 20px;
  font-weight: 800;
  color: #222;
  letter-spacing: -0.3px;
}

/* Settings Menu */
.settings-menu-list {
  background: #fff;
  border-radius: 12px;
  overflow: hidden;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
  margin-bottom: 24px;
}

.settings-menu-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 18px 16px;
  border-bottom: 1px solid #f0f0f0;
  cursor: pointer;
  transition: background 0.15s;
}

.settings-menu-item:last-child {
  border-bottom: none;
}

.settings-menu-item:active {
  background: #f9f9f9;
}

.menu-label {
  font-size: 18px;
  font-weight: 600;
  color: #333;
}

.menu-label-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}

.menu-arrow {
  color: #ccc;
  font-size: 19px;
}

.pending-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  border-radius: 10px;
  background: #ff4757;
  color: #fff;
  font-size: 15px;
  font-weight: 700;
  margin-left: 8px;
  top: -2px;
  position: relative;
}

.leave-badge {
  background: #ff8c00;
}

.menu-tag {
  padding: 4px 12px;
  border-radius: 6px;
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
}

.tag-info {
  background: #4CAF50;
  color: #fff;
}

.tag-select {
  background: #FF9800;
  color: #fff;
}

/* Danger Section */
.danger-section {
  text-align: center;
  padding: 16px 0;
}

.danger-link {
  font-size: 17px;
  color: #ff4757;
  font-weight: 600;
  cursor: pointer;
  transition: opacity 0.15s;
}

.danger-link:active {
  opacity: 0.7;
}

.bank-summary {
  font-size: 15px;
  color: #888;
  font-weight: 400;
}

.payout-status {
  margin-left: 6px;
  padding: 1px 6px;
  border-radius: 4px;
  font-size: 15px;
  font-weight: 600;
}

.payout-status--ok { background: #e8f5e9; color: #2e7d32; }
.payout-status--fail { background: #fdecea; color: #c62828; }
.payout-status--wait { background: #fff3e0; color: #ef6c00; }
.payout-status--none { background: #f0f0f0; color: #888; }

.bank-desc {
  margin: 0 0 12px;
  font-size: 16px;
  color: #555;
  line-height: 1.6;
}

.bank-error {
  margin-bottom: 12px;
  padding: 8px 10px;
  border-radius: 6px;
  background: #fdecea;
  color: #c62828;
  font-size: 15px;
  line-height: 1.5;
}

.bank-hint {
  margin: 4px 0 0;
  font-size: 15px;
  color: #999;
}

/* Delegate Dialog */
.delegate-desc {
  font-size: 16px;
  color: #666;
  line-height: 1.6;
  margin-bottom: 14px;
}

.delegate-loading,
.delegate-empty {
  text-align: center;
  padding: 24px 0;
  color: #aaa;
  font-size: 16px;
}

.member-list {
  max-height: 300px;
  overflow-y: auto;
}

.member-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 6px;
  border-bottom: 1px solid #f5f5f5;
  cursor: pointer;
  border-radius: 8px;
  transition: background 0.1s;
}

.member-item:last-child {
  border-bottom: none;
}

.member-item:hover {
  background: #f9f9f9;
}

.member-avatar {
  width: 38px;
  height: 38px;
  border-radius: 50%;
  background: #061da1;
  color: #fff;
  font-size: 19px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.member-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.member-name {
  font-size: 17px;
  font-weight: 600;
  color: #222;
}

.member-position {
  font-size: 15px;
  color: #999;
}

.member-select-btn {
  font-size: 15px;
  font-weight: 700;
  color: #FF9800;
  padding: 4px 10px;
  border: 1px solid #FF9800;
  border-radius: 6px;
}

/* Confirm Step */
.confirm-step {
  text-align: center;
  padding: 8px 0 4px;
}

.confirm-icon {
  font-size: 44px;
  color: #FF9800;
  margin-bottom: 12px;
}

.confirm-msg {
  font-size: 18px;
  font-weight: 600;
  color: #222;
  line-height: 1.7;
  margin-bottom: 8px;
}

.confirm-warn {
  font-size: 15px;
  color: #ff4757;
}
</style>
