<template>
  <div class="user-wrap">
    <div class="user-title">
      <div class="tl__box">
        <p class="tl">정산 관리</p>
        <p class="usernumber">매치 참가비 · 팀 월회비 · 팀 가입비를 팀 운영자 계좌로 정산합니다 (리그 참여비는 본사 수익으로 정산 대상이 아닙니다)</p>
      </div>
    </div>

    <el-tabs v-model="activeTab" type="border-card" @tab-click="onTabClick">
      <!-- 월별 정산 탭 -->
      <el-tab-pane label="월별 정산" name="monthly">
        <div class="filter-row">
          <el-date-picker
            v-model="monthlyPeriod"
            type="month"
            placeholder="월 선택"
            value-format="yyyy-MM"
            style="width:160px"
          />
          <el-button type="primary" @click="fetchMonthlySummary" :loading="monthlyLoading" style="margin-left:8px">
            조회
          </el-button>
          <el-select v-model="monthlyItemType" placeholder="구분 전체" clearable style="width:140px;margin-left:8px">
            <el-option v-for="t in itemTypes" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
          <el-select v-model="monthlyStatus" placeholder="정산 상태 전체" clearable style="width:140px">
            <el-option label="미완료" value="PENDING" />
            <el-option label="완료" value="COMPLETED" />
          </el-select>
          <el-input v-model="monthlyTeamName" placeholder="팀명 검색" clearable style="width:160px" />
          <span v-if="settlementDays" style="margin-left:8px;color:#909399;font-size:13px">
            매치 참가비는 경기 완료 후 {{ settlementDays }}일 경과한 건만 집계 / 월회비 · 가입비는 결제 즉시 집계
          </span>
        </div>

        <!-- 구분별 통계 (현재 필터 기준) -->
        <div class="stat-row">
          <div class="stat-card stat-card--total">
            <p class="stat-card__label">전체 정산 대상</p>
            <p class="stat-card__amount">{{ formatWon(monthlyStats.total.amount) }}</p>
            <p class="stat-card__count">{{ monthlyStats.total.count }}건 · {{ filteredMonthlySummary.length }}개 팀</p>
          </div>
          <div v-for="t in itemTypes" :key="t.value" class="stat-card">
            <p class="stat-card__label"><el-tag :type="t.tag" size="mini">{{ t.label }}</el-tag></p>
            <p class="stat-card__amount">{{ formatWon(monthlyStats[t.value].amount) }}</p>
            <p class="stat-card__count">{{ monthlyStats[t.value].count }}건 · {{ percentOf(monthlyStats[t.value].amount, monthlyStats.total.amount) }}</p>
          </div>
        </div>

        <el-table
          :data="filteredMonthlySummary"
          v-loading="monthlyLoading"
          :header-cell-style="{ background: '#0f2027', color: '#fff', padding: '8px 0' }"
          :default-sort="{ prop: 'totalAmount', order: 'descending' }"
          show-summary
          :summary-method="monthlySummaryRow"
          border
          style="margin-top:16px"
        >
          <el-table-column label="팀명" prop="teamName" min-width="130" sortable />
          <el-table-column label="건수" prop="itemCount" width="80" align="center" sortable>
            <template slot-scope="scope">
              <el-button type="text" @click="openModal(scope.row)">
                {{ scope.row.itemCount }}건
              </el-button>
            </template>
          </el-table-column>
          <el-table-column
            v-for="t in itemTypes"
            :key="t.value"
            :label="t.label"
            :prop="t.amountKey"
            width="125"
            align="right"
            sortable
          >
            <template slot-scope="scope">
              <span v-if="scope.row[t.countKey] > 0">
                {{ formatWon(scope.row[t.amountKey]) }}
                <span class="sub-count">({{ scope.row[t.countKey] }}건)</span>
              </span>
              <span v-else class="sub-count">-</span>
            </template>
          </el-table-column>
          <el-table-column label="정산금액" prop="totalAmount" width="130" align="right" sortable>
            <template slot-scope="scope">
              <strong>{{ formatWon(scope.row.totalAmount) }}</strong>
            </template>
          </el-table-column>
          <el-table-column label="은행" prop="bankName" width="100" />
          <el-table-column label="계좌번호" prop="bankAccount" min-width="150" />
          <el-table-column label="정산 상태" width="100" align="center">
            <template slot-scope="scope">
              <el-tag v-if="scope.row.alreadySettled" type="success" size="small">완료</el-tag>
              <el-tag v-else type="warning" size="small">미완료</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="액션" width="120" align="center">
            <template slot-scope="scope">
              <el-button
                v-if="!scope.row.alreadySettled"
                size="mini"
                type="primary"
                @click="openCompleteDialog(scope.row)"
              >
                정산하기
              </el-button>
              <span v-else style="color:#67c23a;font-size:13px">완료됨</span>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- 건별 내역 탭 -->
      <el-tab-pane label="건별 내역" name="items">
        <div class="filter-row">
          <el-date-picker
            v-model="itemDateRange"
            type="daterange"
            range-separator="~"
            start-placeholder="시작일"
            end-placeholder="종료일"
            value-format="yyyy-MM-dd"
            style="width:260px"
          />
          <el-input
            v-model="itemTeamName"
            placeholder="팀명 검색 (선택)"
            style="width:160px;margin-left:8px"
            clearable
          />
          <el-select v-model="itemType" placeholder="구분 전체" clearable style="width:140px" @change="searchDetailItems">
            <el-option v-for="t in itemTypes" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
          <el-button type="primary" @click="searchDetailItems" :loading="itemsLoading" style="margin-left:8px">
            조회
          </el-button>
        </div>

        <!-- 구분별 통계 (기간·팀명 기준, 구분 필터와 무관) — 카드를 누르면 해당 구분만 필터 -->
        <div v-if="itemStats.length" class="stat-row">
          <div
            :class="['stat-card', 'stat-card--total', 'stat-card--clickable', { 'stat-card--active': !itemType }]"
            @click="selectItemType('')"
          >
            <p class="stat-card__label">전체</p>
            <p class="stat-card__amount">{{ formatWon(itemStatsTotal.amount) }}</p>
            <p class="stat-card__count">{{ itemStatsTotal.count }}건</p>
          </div>
          <div
            v-for="stat in itemStats"
            :key="stat.itemType"
            :class="['stat-card', 'stat-card--clickable', { 'stat-card--active': itemType === stat.itemType }]"
            @click="selectItemType(stat.itemType)"
          >
            <p class="stat-card__label">
              <el-tag :type="typeTag(stat.itemType)" size="mini">{{ typeLabel(stat.itemType) }}</el-tag>
            </p>
            <p class="stat-card__amount">{{ formatWon(stat.totalAmount) }}</p>
            <p class="stat-card__count">{{ stat.itemCount }}건 · {{ percentOf(stat.totalAmount, itemStatsTotal.amount) }}</p>
          </div>
        </div>

        <el-table
          :data="detailItems"
          v-loading="itemsLoading"
          :header-cell-style="{ background: '#0f2027', color: '#fff', padding: '8px 0' }"
          :default-sort="{ prop: 'createdDate', order: 'descending' }"
          border
          style="margin-top:16px"
          @sort-change="onItemsSortChange"
        >
          <el-table-column label="결제일시" prop="createdDate" width="160" sortable="custom">
            <template slot-scope="scope">{{ scope.row.createdDate | parseDate }}</template>
          </el-table-column>
          <el-table-column label="구분" width="100" align="center">
            <template slot-scope="scope">
              <el-tag :type="typeTag(scope.row.itemType)" size="mini">{{ typeLabel(scope.row.itemType) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="팀명" prop="teamName" width="130" />
          <el-table-column label="항목 / 경기장" prop="stadiumName" min-width="150" show-overflow-tooltip />
          <el-table-column label="매치일 / 결제일" prop="matchDate" width="120" align="center" />
          <el-table-column label="결제자" prop="userName" width="110" />
          <el-table-column label="금액" prop="amount" width="120" align="right" sortable="custom">
            <template slot-scope="scope">{{ formatWon(scope.row.amount) }}</template>
          </el-table-column>
        </el-table>

        <el-pagination
          v-if="itemsTotal > 0"
          :current-page="itemsPage + 1"
          :page-size="itemsSize"
          :total="itemsTotal"
          layout="prev, pager, next"
          style="margin-top:16px;text-align:right"
          @current-change="onItemsPageChange"
        />
      </el-tab-pane>

      <!-- 정산 이력 탭 -->
      <el-tab-pane label="정산 이력" name="history">
        <el-button type="primary" @click="fetchHistory" :loading="historyLoading" style="margin-bottom:16px">
          새로고침
        </el-button>

        <el-table
          :data="historyList"
          v-loading="historyLoading"
          :header-cell-style="{ background: '#0f2027', color: '#fff', padding: '8px 0' }"
          border
        >
          <el-table-column label="기간" prop="period" width="100" align="center" />
          <el-table-column label="팀명" prop="teamName" min-width="130" />
          <el-table-column label="건수" prop="itemCount" width="70" align="center" />
          <el-table-column label="정산금액" width="130" align="right">
            <template slot-scope="scope">{{ Number(scope.row.totalAmount).toLocaleString() }}원</template>
          </el-table-column>
          <el-table-column label="은행" prop="bankName" width="100" />
          <el-table-column label="계좌번호" prop="bankAccount" min-width="150" />
          <el-table-column label="상태" width="90" align="center">
            <template slot-scope="scope">
              <el-tag :type="scope.row.status === 'COMPLETED' ? 'success' : 'warning'" size="small">
                {{ scope.row.status === 'COMPLETED' ? '완료' : '대기' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="완료일" width="160">
            <template slot-scope="scope">{{ scope.row.settledAt | parseDate }}</template>
          </el-table-column>
          <el-table-column label="메모" prop="adminNote" min-width="160" show-overflow-tooltip />
        </el-table>

        <el-pagination
          v-if="historyTotal > 0"
          :current-page="historyPage + 1"
          :page-size="historySize"
          :total="historyTotal"
          layout="prev, pager, next"
          style="margin-top:16px;text-align:right"
          @current-change="onHistoryPageChange"
        />
      </el-tab-pane>

      <!-- 정산 설정 탭 -->
      <!-- <el-tab-pane label="정산 설정" name="config">
        <div style="max-width:520px;padding:8px 0">
          <el-form :model="configForm" label-width="180px" size="small">
            <el-form-item label="정산 대기 일수 (N일)">
              <el-input-number
                v-model="configForm.settlementDays"
                :min="0"
                :max="30"
                controls-position="right"
                style="width:120px"
              />
              <span style="margin-left:8px;color:#909399;font-size:12px">
                경기 완료 후 이 일수가 지난 건만 정산 집계됩니다
              </span>
            </el-form-item>

            <el-form-item label="월별 정산서 자동 생성">
              <el-switch
                v-model="configForm.autoSettleEnabled"
                active-text="사용"
                inactive-text="미사용"
              />
              <div style="margin-top:4px;color:#909399;font-size:12px">
                ON: 매월 지정일 오전 2시에 전월 정산서를 '대기' 상태로 만들어 둡니다.<br>
                이체는 자동으로 되지 않습니다 — 은행에서 직접 이체한 뒤 '정산 완료 처리'를 눌러주세요.
              </div>
            </el-form-item>

            <el-form-item label="정산서 생성 일" v-if="configForm.autoSettleEnabled">
              <el-input-number
                v-model="configForm.autoSettleDay"
                :min="1"
                :max="28"
                controls-position="right"
                style="width:120px"
              />
              <span style="margin-left:8px;color:#909399;font-size:12px">
                매월 {{ configForm.autoSettleDay }}일 (최대 28일)
              </span>
              <el-alert
                type="warning"
                :closable="false"
                style="margin-top:8px"
                title="KG이니시스 정산금 입금일(매월 8일) 이후로 잡아주세요"
                description="본사 계좌에 정산금이 들어오기 전에 팀 지급 작업이 뜨면 이체할 재원이 없습니다."
              />
            </el-form-item>

            <el-form-item label="안내문">
              <el-input
                v-model="configForm.description"
                type="textarea"
                :rows="3"
                placeholder="팀 운영자에게 표시할 안내문 (선택)"
              />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="configSaving" @click="saveConfig">저장</el-button>
            </el-form-item>
          </el-form>
        </div>
      </el-tab-pane> -->
    </el-tabs>

    <!-- 건별 상세 모달 -->
    <el-dialog
      :title="`${modalTeamName} · ${modalPeriod} 건별 내역`"
      :visible.sync="modalVisible"
      width="820px"
    >
      <div v-loading="modalLoading">
        <el-radio-group v-model="modalItemType" size="mini" style="margin-bottom:12px">
          <el-radio-button label="">전체 {{ modalItems.length }}</el-radio-button>
          <el-radio-button v-for="t in itemTypes" :key="t.value" :label="t.value">
            {{ t.label }} {{ modalItems.filter(i => i.itemType === t.value).length }}
          </el-radio-button>
        </el-radio-group>
        <el-table
          :data="filteredModalItems"
          :header-cell-style="{ background: '#0f2027', color: '#fff', padding: '8px 0' }"
          border
          size="small"
          max-height="480"
        >
          <el-table-column label="결제일시" prop="createdDate" width="155" sortable>
            <template slot-scope="scope">{{ scope.row.createdDate | parseDate }}</template>
          </el-table-column>
          <el-table-column label="구분" width="95" align="center">
            <template slot-scope="scope">
              <el-tag :type="typeTag(scope.row.itemType)" size="mini">{{ typeLabel(scope.row.itemType) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="항목 / 경기장" prop="stadiumName" min-width="140" show-overflow-tooltip />
          <el-table-column label="매치일 / 결제일" prop="matchDate" width="110" align="center" />
          <el-table-column label="결제자" prop="userName" width="100" />
          <el-table-column label="금액" prop="amount" width="100" align="right" sortable>
            <template slot-scope="scope">{{ formatWon(scope.row.amount) }}</template>
          </el-table-column>
        </el-table>
        <div v-if="filteredModalItems.length === 0 && !modalLoading" style="text-align:center;padding:24px;color:#909399">
          해당 조건의 내역이 없습니다
        </div>
      </div>
      <span slot="footer">
        <el-button @click="modalVisible = false">닫기</el-button>
      </span>
    </el-dialog>

    <!-- 정산하기 다이얼로그 -->
    <el-dialog title="정산하기" :visible.sync="completeDialogVisible" width="460px">
      <div v-if="selectedRow" style="margin-bottom:16px">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="팀명">{{ selectedRow.teamName }}</el-descriptions-item>
          <el-descriptions-item label="정산금액">
            <strong>{{ selectedRow.totalAmount ? Number(selectedRow.totalAmount).toLocaleString() : 0 }}원</strong>
            ({{ selectedRow.itemCount }}건)
          </el-descriptions-item>
          <el-descriptions-item label="입금 은행">{{ selectedRow.bankName }}</el-descriptions-item>
          <el-descriptions-item label="계좌번호">{{ selectedRow.bankAccount }}</el-descriptions-item>
        </el-descriptions>
        <el-alert
          v-if="!selectedRow.bankAccount"
          type="error"
          title="환불 계좌 미등록"
          description="팀 운영자가 환불 계좌를 등록해야 정산이 가능합니다."
          :closable="false"
          style="margin-top:12px"
        />
      </div>
      <el-input
        v-model="adminNote"
        type="textarea"
        :rows="2"
        placeholder="메모 (선택)"
      />
      <span slot="footer">
        <el-button @click="completeDialogVisible = false">취소</el-button>
        <el-button
          type="primary"
          :loading="completing"
          :disabled="!selectedRow || !selectedRow.bankAccount"
          @click="handleComplete"
        >
          정산 완료 처리
        </el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script lang="ts">
import { Component, Vue } from 'vue-property-decorator';
import {
  getMonthlySummary, getModalItems, getDetailItems, getItemStats,
  getSettlementHistory, getSettlementConfig, updateSettlementConfig,
  createSettlement, completeSettlement,
} from '@/api/settlement';

interface MonthlySummary {
  teamUid: string
  teamName: string
  ownerUid: string
  bankName: string
  bankAccount: string
  totalAmount: number
  itemCount: number
  matchAmount: number
  matchCount: number
  monthlyFeeAmount: number
  monthlyFeeCount: number
  joinFeeAmount: number
  joinFeeCount: number
  period: string
  alreadySettled: boolean
  settlementUid: string | null
}

interface ItemResponse {
  teamName: string
  stadiumName: string
  matchDate: string
  userName: string
  amount: number
  createdDate: string
  itemType: string
}

interface ItemStat {
  itemType: string
  itemCount: number
  totalAmount: number
}

interface StatSum { amount: number, count: number }

// 백엔드 SettlementRepository.SETTLEMENT_ITEMS의 itemType 값과 맞출 것
const ITEM_TYPES = [
  {
    value: 'MATCH', label: '매치 참가비', tag: '', amountKey: 'matchAmount', countKey: 'matchCount',
  },
  {
    value: 'MONTHLY_FEE', label: '월 회비', tag: 'success', amountKey: 'monthlyFeeAmount', countKey: 'monthlyFeeCount',
  },
  {
    value: 'JOIN_FEE', label: '가입비', tag: 'warning', amountKey: 'joinFeeAmount', countKey: 'joinFeeCount',
  },
];

// el-table sort-change(prop + order) → 백엔드 orderBy
const ORDER_BY: Record<string, string> = {
  'createdDate:ascending': 'DATE_ASC',
  'createdDate:descending': 'DATE_DESC',
  'amount:ascending': 'AMOUNT_ASC',
  'amount:descending': 'AMOUNT_DESC',
};

interface HistoryResponse {
  uid: string
  teamUid: string
  teamName: string
  bankName: string
  bankAccount: string
  totalAmount: number
  itemCount: number
  period: string
  status: string
  settledAt: string
  adminNote: string
  createdDate: string
}

@Component({ name: 'SettlementIndex' })
export default class SettlementIndex extends Vue {
  activeTab = 'monthly'

  itemTypes = ITEM_TYPES

  // 월별
  monthlyPeriod = ''
  monthlySummary: MonthlySummary[] = []
  monthlyLoading = false
  settlementDays = 3
  monthlyItemType = ''
  monthlyStatus = ''
  monthlyTeamName = ''

  // 모달
  modalVisible = false
  modalLoading = false
  modalTeamName = ''
  modalPeriod = ''
  modalTeamUid = ''
  modalItems: ItemResponse[] = []
  modalItemType = ''

  // 건별
  itemDateRange: string[] = []
  itemTeamName = ''
  itemType = ''
  itemOrderBy = 'DATE_DESC'
  itemStats: ItemStat[] = []
  detailItems: ItemResponse[] = []
  itemsLoading = false
  itemsPage = 0
  itemsSize = 20
  itemsTotal = 0

  // 이력
  historyList: HistoryResponse[] = []
  historyLoading = false
  historyPage = 0
  historySize = 20
  historyTotal = 0

  // 완료 다이얼로그
  completeDialogVisible = false
  selectedRow: MonthlySummary | null = null
  adminNote = ''
  completing = false

  // 설정
  configForm = { settlementDays: 3, autoSettleEnabled: false, autoSettleDay: 10, description: '' }
  configSaving = false

  // ── 계산값 ─────────────────────────────

  // 월별 필터는 화면에서 처리 — 한 달치 팀 목록이라 전부 받아도 작다
  get filteredMonthlySummary(): MonthlySummary[] {
    const keyword = this.monthlyTeamName.trim();
    const type = ITEM_TYPES.find((t) => t.value === this.monthlyItemType);
    return this.monthlySummary.filter((row) => {
      if (keyword && !(row.teamName || '').includes(keyword)) return false;
      if (this.monthlyStatus === 'COMPLETED' && !row.alreadySettled) return false;
      if (this.monthlyStatus === 'PENDING' && row.alreadySettled) return false;
      if (type && !((row as any)[type.countKey] > 0)) return false;
      return true;
    });
  }

  get monthlyStats(): Record<string, StatSum> {
    const stats: Record<string, StatSum> = { total: { amount: 0, count: 0 } };
    ITEM_TYPES.forEach((t) => {
      const sum = { amount: 0, count: 0 };
      this.filteredMonthlySummary.forEach((row: any) => {
        sum.amount += Number(row[t.amountKey] || 0);
        sum.count += Number(row[t.countKey] || 0);
      });
      stats[t.value] = sum;
      stats.total.amount += sum.amount;
      stats.total.count += sum.count;
    });
    return stats;
  }

  get filteredModalItems(): ItemResponse[] {
    if (!this.modalItemType) return this.modalItems;
    return this.modalItems.filter((item) => item.itemType === this.modalItemType);
  }

  get itemStatsTotal(): StatSum {
    return this.itemStats.reduce((sum, stat) => ({
      amount: sum.amount + Number(stat.totalAmount || 0),
      count: sum.count + Number(stat.itemCount || 0),
    }), { amount: 0, count: 0 });
  }

  created() {
    const now = new Date();
    this.monthlyPeriod = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
    this.fetchConfig();
    this.fetchMonthlySummary();
    this.fetchHistory();
  }

  onTabClick(tab: any) {
    if (tab.name === 'config') this.fetchConfig();
  }

  // ── 설정 ───────────────────────────────

  async fetchConfig() {
    try {
      const res: any = await getSettlementConfig();
      const d = res.data || {};
      this.settlementDays = d.settlementDays || 3;
      this.configForm = {
        settlementDays: d.settlementDays || 3,
        autoSettleEnabled: !!d.autoSettleEnabled,
        autoSettleDay: d.autoSettleDay || 1,
        description: d.description || '',
      };
    } catch (e) { /* ignore */ }
  }

  async saveConfig() {
    this.configSaving = true;
    try {
      await updateSettlementConfig(this.configForm);
      this.settlementDays = this.configForm.settlementDays;
      this.$message.success('설정이 저장되었습니다');
    } catch (e) {
      this.$message.error('저장 실패');
    } finally {
      this.configSaving = false;
    }
  }

  // ── 월별 ───────────────────────────────

  async fetchMonthlySummary() {
    if (!this.monthlyPeriod) return;
    this.monthlyLoading = true;
    try {
      const res: any = await getMonthlySummary(this.monthlyPeriod);
      this.monthlySummary = res.data || [];
    } catch (e) {
      this.$message.error('월별 정산 조회 실패');
    } finally {
      this.monthlyLoading = false;
    }
  }

  // ── 건별 모달 ──────────────────────────

  async openModal(row: MonthlySummary) {
    this.modalTeamName = row.teamName;
    this.modalPeriod = row.period || this.monthlyPeriod;
    this.modalTeamUid = row.teamUid;
    // 월별 탭에서 구분 필터를 걸어둔 상태면 모달도 그 구분으로 열어준다
    this.modalItemType = this.monthlyItemType;
    this.modalVisible = true;
    this.modalLoading = true;
    try {
      const res: any = await getModalItems(row.teamUid, this.modalPeriod);
      this.modalItems = res.data || [];
    } catch (e) {
      this.$message.error('건별 내역 조회 실패');
    } finally {
      this.modalLoading = false;
    }
  }

  // ── 건별 탭 ────────────────────────────

  async fetchDetailItems() {
    if (!this.itemDateRange || this.itemDateRange.length < 2) {
      this.$message.warning('기간을 선택해주세요');
      return;
    }
    this.itemsLoading = true;
    try {
      const range = {
        teamName: this.itemTeamName || undefined,
        startDate: this.itemDateRange[0],
        endDate: this.itemDateRange[1],
      };
      const [res, statsRes]: any[] = await Promise.all([
        getDetailItems({
          ...range,
          itemType: this.itemType || undefined,
          orderBy: this.itemOrderBy,
          page: this.itemsPage,
          size: this.itemsSize,
        }),
        getItemStats(range),
      ]);
      const page = res.data || {};
      this.detailItems = page.content || [];
      this.itemsTotal = page.totalElements || 0;
      this.itemStats = statsRes.data || [];
    } catch (e) {
      this.$message.error('건별 내역 조회 실패');
    } finally {
      this.itemsLoading = false;
    }
  }

  // 조건이 바뀌면 1페이지부터
  searchDetailItems() {
    this.itemsPage = 0;
    this.fetchDetailItems();
  }

  selectItemType(type: string) {
    this.itemType = type;
    this.searchDetailItems();
  }

  onItemsSortChange({ prop, order }: { prop: string, order: string | null }) {
    this.itemOrderBy = (order && ORDER_BY[`${prop}:${order}`]) || 'DATE_DESC';
    this.searchDetailItems();
  }

  onItemsPageChange(page: number) {
    this.itemsPage = page - 1;
    this.fetchDetailItems();
  }

  // ── 표시 헬퍼 ───────────────────────────

  typeLabel(type: string): string {
    return ITEM_TYPES.find((t) => t.value === type)?.label || type;
  }

  typeTag(type: string): string {
    return ITEM_TYPES.find((t) => t.value === type)?.tag || 'info';
  }

  formatWon(value: number | null | undefined): string {
    return `${Number(value || 0).toLocaleString()}원`;
  }

  percentOf(value: number, total: number): string {
    if (!total) return '0%';
    return `${Math.round((Number(value || 0) / total) * 100)}%`;
  }

  // 월별 표 하단 합계 행 — 금액 컬럼만 합산
  monthlySummaryRow({ columns, data }: { columns: any[], data: MonthlySummary[] }): string[] {
    return columns.map((col, index) => {
      if (index === 0) return '합계';
      if (col.property === 'itemCount') {
        return `${data.reduce((sum, row) => sum + Number(row.itemCount || 0), 0)}건`;
      }
      if (col.property === 'totalAmount' || ITEM_TYPES.some((t) => t.amountKey === col.property)) {
        return this.formatWon(data.reduce((sum, row: any) => sum + Number(row[col.property] || 0), 0));
      }
      return '';
    });
  }

  // ── 이력 ───────────────────────────────

  async fetchHistory() {
    this.historyLoading = true;
    try {
      const res: any = await getSettlementHistory({ page: this.historyPage, size: this.historySize });
      const page = res.data || {};
      this.historyList = page.content || [];
      this.historyTotal = page.totalElements || 0;
    } catch (e) {
      this.$message.error('정산 이력 조회 실패');
    } finally {
      this.historyLoading = false;
    }
  }

  onHistoryPageChange(page: number) {
    this.historyPage = page - 1;
    this.fetchHistory();
  }

  // ── 정산하기 ────────────────────────────

  openCompleteDialog(row: MonthlySummary) {
    this.selectedRow = row;
    this.adminNote = '';
    this.completeDialogVisible = true;
  }

  async handleComplete() {
    if (!this.selectedRow) return;
    this.completing = true;
    try {
      let uid = this.selectedRow.settlementUid;
      if (!uid) {
        const createRes: any = await createSettlement({
          teamUid: this.selectedRow.teamUid,
          period: this.selectedRow.period || this.monthlyPeriod,
        });
        uid = createRes.data.uid;
      }
      await completeSettlement(uid!, { adminNote: this.adminNote });
      this.$message.success('정산 완료로 처리했습니다');
      this.completeDialogVisible = false;
      this.fetchMonthlySummary();
      this.fetchHistory();
    } catch (e: any) {
      this.$message.error(e?.response?.data?.message || '정산 처리 실패');
    } finally {
      this.completing = false;
    }
  }
}
</script>

<style lang="scss" scoped>
.stat-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 12px;
}

.stat-card {
  flex: 1 1 180px;
  padding: 12px 16px;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  background: #fff;

  &__label { margin: 0 0 6px; font-size: 13px; color: #606266; }
  &__amount { margin: 0; font-size: 20px; font-weight: 700; color: #303133; }
  &__count { margin: 4px 0 0; font-size: 12px; color: #909399; }

  &--total { background: #f5f7fa; }
  &--clickable { cursor: pointer; transition: border-color 0.15s; }
  &--clickable:hover { border-color: #409eff; }
  &--active { border-color: #409eff; box-shadow: 0 0 0 1px #409eff inset; }
}

.sub-count {
  font-size: 12px;
  color: #909399;
}

.filter-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
}
</style>
