<template>
  <div class="user-wrap">
    <div class="user-title">
      <div class="tl__box">
        <p class="tl">신고 관리</p>
        <p class="usernumber">총 {{ total }}건</p>
      </div>
      <el-radio-group v-model="status" size="small" @change="handleStatusChange">
        <el-radio-button label="PENDING">미처리</el-radio-button>
        <el-radio-button label="REMOVED">삭제 처리</el-radio-button>
        <el-radio-button label="DISMISSED">기각</el-radio-button>
        <el-radio-button label="">전체</el-radio-button>
      </el-radio-group>
    </div>
    <p class="report-guide">App Store 정책상 신고는 24시간 이내에 확인·처리해야 합니다.</p>

    <el-table :data="reports" v-loading="loading" border style="margin-top: 16px">
      <el-table-column label="신고일" width="150" align="center">
        <template slot-scope="{ row }">{{ formatDate(row.createDate) }}</template>
      </el-table-column>
      <el-table-column label="유형" width="70" align="center">
        <template slot-scope="{ row }">{{ row.targetType === 'POST' ? '게시글' : '댓글' }}</template>
      </el-table-column>
      <el-table-column label="신고 내용">
        <template slot-scope="{ row }">
          <p class="report-content">{{ row.targetContent }}</p>
        </template>
      </el-table-column>
      <el-table-column label="작성자" width="100" align="center">
        <template slot-scope="{ row }">{{ row.targetUserName || '-' }}</template>
      </el-table-column>
      <el-table-column label="사유" width="160">
        <template slot-scope="{ row }">
          {{ row.reason }}
          <p v-if="row.reasonDetail" class="report-detail">{{ row.reasonDetail }}</p>
        </template>
      </el-table-column>
      <el-table-column label="신고자" width="100" align="center">
        <template slot-scope="{ row }">{{ row.reporterName || '-' }}</template>
      </el-table-column>
      <el-table-column label="처리" width="170" align="center">
        <template slot-scope="{ row }">
          <template v-if="row.status === 'PENDING'">
            <el-button size="mini" type="danger" @click="handleProcess(row, 'REMOVED')">콘텐츠 삭제</el-button>
            <el-button size="mini" @click="handleProcess(row, 'DISMISSED')">기각</el-button>
          </template>
          <span v-else>{{ row.status === 'REMOVED' ? '삭제됨' : '기각' }}<br>{{ formatDate(row.processDate) }}</span>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-if="total > size"
      style="margin-top: 16px; text-align: center"
      layout="prev, pager, next"
      :total="total"
      :page-size="size"
      :current-page.sync="page"
      @current-change="fetchReports"
    />
  </div>
</template>

<script lang="ts">
import { Component, Vue } from 'vue-property-decorator';
import { getReportList, processReport, ReportStatus } from '@/api/report';

@Component
export default class ReportManage extends Vue {
  private loading = false;

  private reports: any[] = [];

  private status: ReportStatus | '' = 'PENDING';

  private page = 1;

  private size = 20;

  private total = 0;

  created(): void {
    this.fetchReports();
  }

  private handleStatusChange(): void {
    this.page = 1;
    this.fetchReports();
  }

  private async fetchReports(): Promise<void> {
    this.loading = true;
    try {
      const res = await getReportList({
        status: this.status || undefined,
        page: this.page - 1,
        size: this.size,
      });
      this.reports = res.data.content || [];
      this.total = res.data.totalElements || 0;
    } finally {
      this.loading = false;
    }
  }

  private async handleProcess(row: any, status: ReportStatus): Promise<void> {
    const message = status === 'REMOVED'
      ? '신고된 콘텐츠를 삭제합니다. 진행하시겠습니까?'
      : '이 신고를 기각하시겠습니까?';
    await this.$confirm(message, '확인', { type: 'warning' });
    await processReport(row.uid, status);
    this.$message.success('처리되었습니다.');
    await this.fetchReports();
  }

  private formatDate(value: string): string {
    return value ? value.replace('T', ' ').substring(0, 16) : '';
  }
}
</script>

<style scoped>
.report-guide { margin-top: 8px; font-size: 13px; color: #909399; }
.report-content { white-space: pre-wrap; word-break: break-all; margin: 0; }
.report-detail { margin: 4px 0 0; font-size: 12px; color: #909399; }
</style>
