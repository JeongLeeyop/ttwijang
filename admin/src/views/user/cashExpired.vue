<template>
  <div class="user-wrap">
    <div class="user-title">
      <div class="tl__box">
        <p class="tl">캐시 소멸 내역</p>
      </div>
    </div>

    <p class="guide">
      충전/지급일로부터 1년이 지난 캐시는 매일 04:00 배치가 소멸 처리합니다(환불 없음, 30일 전 사전 알림).
      회원 탈퇴 시 남은 캐시도 소멸되며(탈퇴 화면에서 동의), 소멸된 금액은 삭제되지 않고 아래와 같이 기록으로 남습니다.
    </p>

    <div class="filter-row">
      <el-date-picker
        v-model="dateRange"
        type="daterange"
        size="small"
        value-format="yyyy-MM-dd"
        range-separator="~"
        start-placeholder="소멸 처리 시작일"
        end-placeholder="종료일"
        @change="applyFilter"
      />
    </div>

    <div v-loading="loading" class="user-content">
      <el-table
        border
        :data="logs"
        :header-cell-style="{ background: '#0f2027', color: '#fff', padding: '8px 0' }"
      >
        <el-table-column label="소멸 처리 일시" width="170">
          <template slot-scope="{ row }">{{ row.createdDate | parseDate }}</template>
        </el-table-column>
        <el-table-column label="사용자" min-width="160">
          <template slot-scope="{ row }">
            <el-link type="primary" @click="goHistory(row)">
              {{ row.userName || '-' }}<span v-if="row.userId" class="sub">({{ row.userId }})</span>
            </el-link>
          </template>
        </el-table-column>
        <el-table-column label="소멸 금액" width="130" align="right">
          <template slot-scope="{ row }">
            <span class="amount-neg">-{{ row.amount.toLocaleString() }}원</span>
          </template>
        </el-table-column>
        <el-table-column label="소멸 후 잔액" width="130" align="right">
          <template slot-scope="{ row }">{{ row.balanceAfter.toLocaleString() }}원</template>
        </el-table-column>
        <el-table-column label="사유" width="110" align="center">
          <template slot-scope="{ row }">
            <el-tag :type="row.reason === 'WITHDRAW' ? 'danger' : 'info'" size="small">
              {{ row.reason === 'WITHDRAW' ? '회원 탈퇴' : '유효기간 만료' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="원 거래" width="90" align="center">
          <template slot-scope="{ row }">{{ lotTypeLabel(row.lotType) }}</template>
        </el-table-column>
        <el-table-column label="원 충전/지급일" width="170">
          <template slot-scope="{ row }">{{ row.lotCreatedDate | parseDate }}</template>
        </el-table-column>
        <el-table-column label="소멸 기준일" width="170">
          <template slot-scope="{ row }">{{ row.expireDate | parseDate }}</template>
        </el-table-column>
      </el-table>

      <Pagination
        :total="totalElements"
        :page.sync="currentPage"
        :limit.sync="pageSize"
        @pagination="fetchLogs"
      />
    </div>
  </div>
</template>

<script lang="ts">
import { Component, Vue } from 'vue-property-decorator';
import { getAdminExpiredLogs } from '@/api/cash';
import Pagination from '@/components/Pagination/index.vue';

@Component({ name: 'CashExpiredLog', components: { Pagination } })
export default class extends Vue {
  private loading = false;

  private logs: any[] = [];

  private totalElements = 0;

  private currentPage = 1;

  private pageSize = 20;

  private dateRange: string[] | null = null;

  created() {
    this.fetchLogs();
  }

  async fetchLogs() {
    this.loading = true;
    try {
      const res = await getAdminExpiredLogs({
        page: this.currentPage,
        size: this.pageSize,
        startDate: this.dateRange ? this.dateRange[0] : undefined,
        endDate: this.dateRange ? this.dateRange[1] : undefined,
      });
      this.logs = res.data.content || [];
      this.totalElements = res.data.totalElements || 0;
    } catch {
      this.$message.error('소멸 내역을 불러오는데 실패했습니다.');
    } finally {
      this.loading = false;
    }
  }

  applyFilter() {
    this.currentPage = 1;
    this.fetchLogs();
  }

  lotTypeLabel(type: string): string {
    const map: Record<string, string> = { CHARGE: '충전', EARN: '지급' };
    return map[type] || '-';
  }

  goHistory(row: any) {
    this.$router.push({
      name: 'UserPointHistory',
      params: { userUid: row.userUid, userName: row.userName },
    });
  }
}
</script>

<style scoped>
.guide { font-size: 13px; color: #666; margin-bottom: 12px; }
.filter-row { margin-bottom: 12px; }
.sub { margin-left: 4px; color: #999; font-size: 12px; }
.amount-neg { color: #f56c6c; font-weight: 600; }
</style>
