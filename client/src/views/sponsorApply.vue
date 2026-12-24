<template>
  <div class="sponsor-apply-page">
    <div class="header">
      <button class="back-button" @click="$router.go(-1)">
        <i class="el-icon-arrow-left"></i>
      </button>
      <h1 class="header-title">팀 광고 신청</h1>
    </div>

    <div class="content">
      <div class="form-container">
        <!-- 캐시 잔액 -->
        <div class="balance-card">
          <span class="balance-label">보유 캐시</span>
          <span class="balance-amount">{{ balance.toLocaleString() }}원</span>
        </div>

        <!-- 구단주 안내 -->
        <div v-if="ownerThreshold > 0" class="owner-info-card">
          <i class="el-icon-star-on"></i>
          <span>
            <strong>{{ ownerThreshold.toLocaleString() }}원 이상</strong> 광고 시,
            구단주가 없는 팀의 구단주가 됩니다.
          </span>
        </div>

        <!-- 팀 검색 -->
        <div class="form-section">
          <label class="form-label">팀 선택</label>
          <el-select
            v-model="selectedTeamUid"
            filterable
            remote
            reserve-keyword
            placeholder="팀 이름 검색"
            :remote-method="searchTeams"
            :loading="teamSearchLoading"
            :popper-append-to-body="false"
            class="full-width"
            @change="onTeamChange"
          >
            <el-option
              v-for="t in teamOptions"
              :key="t.uid"
              :label="t.name"
              :value="t.uid"
            />
          </el-select>
        </div>

        <!-- 선택된 팀 정보 -->
        <div v-if="selectedTeam" class="selected-team-card">
          <div class="team-info-row">
            <span class="team-name">{{ selectedTeam.name }}</span>
            <span v-if="selectedTeam.sponsorOwnerUid" class="owner-badge has-owner">구단주 있음</span>
            <span v-else class="owner-badge no-owner">구단주 없음</span>
          </div>
          <div class="team-manner">
            매너점수 {{ selectedTeam.mannerScore ? selectedTeam.mannerScore.toFixed(1) : '-' }}
          </div>
        </div>

        <!-- 광고 금액 -->
        <div class="form-section">
          <label class="form-label">광고 금액 (최소 1,000원)</label>
          <el-input
            v-model.number="amount"
            type="number"
            placeholder="금액을 입력하세요 (1,000원 단위)"
            :min="1000"
            :step="1000"
            class="full-width"
            @change="snapToThousand"
          >
            <template slot="append">원</template>
          </el-input>
          <div v-if="amount > 0 && ownerThreshold > 0" class="amount-hint">
            <span v-if="amount >= ownerThreshold && selectedTeam && !selectedTeam.sponsorOwnerUid" class="hint-owner">
              구단주로 등록됩니다!
            </span>
            <span v-else-if="amount >= ownerThreshold && selectedTeam && selectedTeam.sponsorOwnerUid" class="hint-warn">
              이미 구단주가 있어 일반 광고로 처리됩니다.
            </span>
          </div>
        </div>

        <!-- 광고 메시지 -->
        <div class="form-section">
          <label class="form-label">광고 메시지 (선택)</label>
          <el-input
            v-model="message"
            type="textarea"
            :rows="3"
            placeholder="응원 메시지를 남겨보세요"
            :maxlength="80"
            show-word-limit
          />
        </div>

        <!-- 광고 배너 이미지 -->
        <div class="form-section">
          <label class="form-label">광고 배너 이미지 (선택)</label>
          <p class="banner-hint">이미지를 첨부하면 팀 페이지 상단 광고 배너에 노출됩니다.</p>
          <el-upload
            class="banner-image-upload"
            action="#"
            :auto-upload="false"
            :on-change="handleImageChange"
            :show-file-list="false"
            :limit="1"
            accept="image/*"
          >
            <div class="banner-upload-area" v-if="!bannerImage">
              <i class="el-icon-picture-outline"></i>
              <span>배너 이미지 업로드</span>
            </div>
            <div class="banner-preview-area" v-else>
              <img :src="bannerImage" class="banner-preview-image">
              <button class="banner-remove-btn" type="button" @click.stop="removeImage">
                <i class="el-icon-close"></i>
              </button>
            </div>
          </el-upload>
        </div>

        <!-- 제출 버튼 -->
        <button
          class="submit-btn"
          :disabled="!canSubmit || isSubmitting"
          @click="submit"
        >
          <span v-if="isSubmitting"><i class="el-icon-loading"></i> 처리 중...</span>
          <span v-else>광고 신청하기</span>
        </button>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import { searchTeams } from '@/api/team';
import { getSponsorFee } from '@/api/sponsor';
import { getWallet, sponsorTeam } from '@/api/cash';
import { uploadFile } from '@/api/attachedFile';

const MAX_BANNER_FILE_SIZE = 100 * 1024 * 1024;

@Component
export default class SponsorApply extends Vue {
  private ownerThreshold = 0;

  private balance = 0;

  private teamOptions: any[] = [];

  private teamSearchLoading = false;

  private selectedTeamUid = '';

  private selectedTeam: any = null;

  private amount = 0;

  private message = '';

  private bannerImage = '';

  private bannerImageFile: File | null = null;

  private isSubmitting = false;

  get canSubmit(): boolean {
    return !!this.selectedTeamUid
      && this.amount >= 1000
      && this.amount % 1000 === 0
      && this.amount <= this.balance;
  }

  async created(): Promise<void> {
    await Promise.all([this.fetchFee(), this.fetchBalance()]);
  }

  beforeDestroy(): void {
    if (this.bannerImage.startsWith('blob:')) {
      URL.revokeObjectURL(this.bannerImage);
    }
  }

  private async fetchFee(): Promise<void> {
    try {
      const res = await getSponsorFee();
      this.ownerThreshold = res.data?.amount || 0;
    } catch (e) {
      // 무시
    }
  }

  private async fetchBalance(): Promise<void> {
    try {
      const res = await getWallet();
      this.balance = res.data?.balance || 0;
    } catch (e) {
      this.balance = 0;
    }
  }

  private snapToThousand(): void {
    if (this.amount > 0) {
      this.amount = Math.round(this.amount / 1000) * 1000;
    }
  }

  private handleImageChange(file: any): void {
    if (file.raw.size > MAX_BANNER_FILE_SIZE) {
      this.$message.error('파일 용량은 100MB를 초과할 수 없습니다.');
      return;
    }
    if (this.bannerImage.startsWith('blob:')) {
      URL.revokeObjectURL(this.bannerImage);
    }
    this.bannerImageFile = file.raw;
    this.bannerImage = URL.createObjectURL(file.raw);
  }

  private removeImage(): void {
    if (this.bannerImage.startsWith('blob:')) {
      URL.revokeObjectURL(this.bannerImage);
    }
    this.bannerImage = '';
    this.bannerImageFile = null;
  }

  private async searchTeams(keyword: string): Promise<void> {
    if (!keyword || keyword.trim() === '') {
      this.teamOptions = [];
      return;
    }
    this.teamSearchLoading = true;
    try {
      const res = await searchTeams(keyword);
      const data = res.data;
      // 응답이 배열이면 직접 사용, 객체이면 content 필드 추출
      if (Array.isArray(data)) {
        this.teamOptions = data;
      } else if (data && Array.isArray(data.content)) {
        this.teamOptions = data.content;
      } else {
        this.teamOptions = [];
      }
    } catch (error) {
      console.error('팀 검색 실패:', error);
      this.teamOptions = [];
    } finally {
      this.teamSearchLoading = false;
    }
  }

  private onTeamChange(uid: string): void {
    this.selectedTeam = this.teamOptions.find((t) => t.uid === uid) || null;
  }

  private async submit(): Promise<void> {
    if (!this.canSubmit) return;
    if (this.amount > this.balance) {
      this.$message.error('캐시 잔액이 부족합니다.');
      return;
    }

    this.isSubmitting = true;
    try {
      let bannerImageUrl: string | undefined;
      if (this.bannerImageFile) {
        const formData = new FormData();
        formData.append('file', this.bannerImageFile);
        const uploadResponse = await uploadFile('/attached-file', formData);
        const uploadedFile = uploadResponse.data;
        if (uploadedFile && uploadedFile.uid) {
          bannerImageUrl = `/api/attached-file/${uploadedFile.uid}`;
        }
      }

      await sponsorTeam({
        teamUid: this.selectedTeamUid,
        amount: this.amount,
        message: this.message || undefined,
        bannerImageUrl,
      });
      this.$message.success('광고 신청이 완료되었습니다!');
      this.$router.go(-1);
    } catch (e: any) {
      // 앱 인터셉터는 오류 메시지를 띄우지 않는다 — 예전엔 잔액 부족·광고 불가 팀이어도 아무 반응이 없었다
      this.$message.error(e?.response?.data?.message || '광고 신청에 실패했습니다.');
    } finally {
      this.isSubmitting = false;
    }
  }
}
</script>

<style scoped>
/* authLayout이 height:100vh + overflow:hidden 이라 페이지가 직접 스크롤 컨테이너가 돼야 함 */
.sponsor-apply-page {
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
  font-size: 24px;
  color: #333;
  cursor: pointer;
  padding: 4px;
}

.header-title {
  font-size: 20px;
  font-weight: 700;
  color: #222;
  margin: 0;
}

.content {
  padding: 16px;
}

.form-container {
  max-width: 500px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.balance-card {
  background: #fff;
  border-radius: 12px;
  padding: 16px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.balance-label {
  font-size: 17px;
  color: #666;
}

.balance-amount {
  font-size: 20px;
  font-weight: 800;
  color: #061da1;
}

.owner-info-card {
  background: #e8eaf6;
  border-radius: 10px;
  padding: 12px 14px;
  display: flex;
  align-items: flex-start;
  gap: 8px;
  font-size: 16px;
  color: #333;
  line-height: 1.5;
}

.owner-info-card i {
  color: #ffc107;
  font-size: 19px;
  margin-top: 1px;
}

.form-section {
  background: #fff;
  border-radius: 12px;
  padding: 16px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.form-label {
  font-size: 16px;
  font-weight: 600;
  color: #555;
}

.full-width {
  width: 100%;
}

.selected-team-card {
  background: #fff;
  border-radius: 12px;
  padding: 14px 16px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.team-info-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 4px;
}

.team-name {
  font-size: 18px;
  font-weight: 700;
  color: #222;
}

.owner-badge {
  font-size: 15px;
  padding: 2px 8px;
  border-radius: 10px;
  font-weight: 600;
}

.has-owner {
  background: #fce4ec;
  color: #c62828;
}

.no-owner {
  background: #e8f5e9;
  color: #2e7d32;
}

.team-manner {
  font-size: 15px;
  color: #aaa;
}

.amount-hint {
  font-size: 15px;
  margin-top: 2px;
}

.hint-owner {
  color: #2e7d32;
  font-weight: 600;
}

.hint-warn {
  color: #e65100;
}

.banner-hint {
  font-size: 15px;
  color: #999;
  margin: 0;
}

.banner-image-upload {
  width: 100%;
}

.banner-upload-area {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 140px;
  border: 1px dashed #ccc;
  border-radius: 10px;
  color: #999;
  font-size: 16px;
  cursor: pointer;
}

.banner-upload-area i {
  font-size: 26px;
}

.banner-preview-area {
  position: relative;
  width: 100%;
}

.banner-preview-image {
  width: 100%;
  height: 140px;
  object-fit: cover;
  border-radius: 10px;
  display: block;
}

.banner-remove-btn {
  position: absolute;
  top: 6px;
  right: 6px;
  width: 24px;
  height: 24px;
  border: none;
  border-radius: 50%;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 15px;
}

.submit-btn {
  width: 100%;
  padding: 15px;
  background: #061da1;
  color: #fff;
  border: none;
  border-radius: 12px;
  font-size: 19px;
  font-weight: 700;
  cursor: pointer;
  transition: opacity 0.2s;
  margin-top: 6px;
}

.submit-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
</style>
