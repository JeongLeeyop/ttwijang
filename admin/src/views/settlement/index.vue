<template>
  <div class="user-wrap">
    <div class="user-title">
      <div class="tl__box">
        <p class="tl">정산 관리</p>
        <p class="usernumber">매치 참가비 · 팀 월회비 · 팀 가입비 · 광고비를 수수료를 떼고 KG이니시스 지급대행으로 팀 계좌에 송금합니다 (리그·게스트 참가비는 본사 수익)</p>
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
          <el-select v-model="monthlyStatus" placeholder="정산 상태 전체" clearable style="width:150px">
            <el-option v-for="(v, k) in statusMeta" :key="k" :label="v.label" :value="k" />
          </el-select>
          <el-input v-model="monthlyTeamName" placeholder="팀명 검색" clearable style="width:160px" />
        </div>

        <!-- 이니시스 지급대행 작업 -->
        <div class="payout-bar">
          <el-alert
            v-if="!payoutApiConfigured"
            type="warning"
            :closable="false"
            show-icon
            title="이니시스 지급대행 API KEY가 서버에 설정되지 않았습니다 — 지급 계좌 등록·지급 요청을 할 수 없고 수동 이체 완료만 가능합니다 (application.yml inicis.payout.api-key)"
          />
          <template v-else>
            <el-button size="small" type="primary" plain :loading="batchRunning" @click="handleBatch(false)">
              {{ monthlyPeriod }} 정산서 일괄 생성
            </el-button>
            <el-button size="small" type="primary" :loading="batchRunning" @click="handleBatch(true)">
              일괄 생성 + 지급 요청
            </el-button>
            <el-button size="small" :loading="syncing" @click="handleSync">송금결과 확인</el-button>
            <span class="payout-balance">
              지급대행 잔액:
              <strong v-if="balance !== null">{{ formatWon(balance) }}</strong>
              <span v-else-if="balanceError" class="sub-count">{{ balanceError }}</span>
              <el-button type="text" size="mini" :loading="balanceLoading" @click="fetchBalance">조회</el-button>
            </span>
          </template>
        </div>

        <!-- 정산 규칙 요약 — 담당자가 표를 읽기 전에 알아야 할 것 3가지 -->
        <div class="rule-panel">
          <div class="rule-card">
            <p class="rule-card__title">지급액 계산</p>
            <p class="rule-formula">
              <span>총액</span>
              <span class="rule-formula__op">−</span>
              <span>수수료 <strong>{{ feeRateText }}%</strong></span>
              <span class="rule-formula__op">−</span>
              <span>송금 <strong>{{ formatWon(configForm.transferFee) }}</strong></span>
              <span class="rule-formula__op">=</span>
              <span class="rule-formula__result">지급액</span>
            </p>
            <p class="rule-card__note">정산서가 없는 팀은 현재 설정 기준 <strong>예상값</strong> · 수수료는 정산 설정 탭에서 변경</p>
          </div>
          <div class="rule-card">
            <p class="rule-card__title">어느 달 정산에 들어가나</p>
            <ul class="rule-list">
              <li><el-tag size="mini">매치 참가비</el-tag> <strong>경기일</strong> 기준 · 경기 완료 후 {{ settlementDays }}일 지난 건만</li>
              <li><el-tag size="mini" type="success">월회비</el-tag> <el-tag size="mini" type="warning">가입비</el-tag> <el-tag size="mini" type="danger">광고비</el-tag> <strong>결제일</strong> 기준</li>
              <li>조건이 안 된 건은 <strong>다음 달로 자동 이월</strong></li>
            </ul>
          </div>
          <div class="rule-card">
            <p class="rule-card__title">생성·지급 일정</p>
            <ul class="rule-list">
              <li><strong>끝난 달</strong>만 생성 · 금액은 <strong>생성 시점에 확정</strong></li>
              <li>지급은 <strong>익일지급</strong>(다음 평일)</li>
              <li>송금 결과 자동 확인 <strong>매일 9·12·15·18시</strong></li>
            </ul>
          </div>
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
          <el-table-column label="총액" prop="grossAmount" width="120" align="right" sortable>
            <template slot-scope="scope">{{ formatWon(scope.row.grossAmount) }}</template>
          </el-table-column>
          <el-table-column label="수수료" prop="totalFee" width="120" align="right">
            <template slot-scope="scope">
              <span class="sub-count">−{{ formatWon(totalFee(scope.row)) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="지급액" prop="totalAmount" width="130" align="right" sortable>
            <template slot-scope="scope">
              <strong>{{ formatWon(scope.row.totalAmount) }}</strong>
            </template>
          </el-table-column>
          <el-table-column label="지급 계좌 (이니시스)" min-width="190">
            <template slot-scope="scope">
              <div v-if="scope.row.payoutAccountStatus">
                <el-tag :type="accountMeta[scope.row.payoutAccountStatus].tag" size="mini">
                  {{ accountMeta[scope.row.payoutAccountStatus].label }}
                </el-tag>
                <span class="sub-count">
                  {{ bankName(scope.row.payoutBankCode) }} {{ scope.row.payoutAccountNo }} ({{ scope.row.payoutAccountHolder }})
                </span>
              </div>
              <span v-else class="sub-count">미등록 · 앱 환불계좌 {{ scope.row.bankName || '-' }} {{ scope.row.bankAccount || '' }}</span>
              <el-button type="text" size="mini" :disabled="!payoutApiConfigured" @click="openAccountDialog(scope.row)">
                {{ scope.row.payoutAccountStatus ? '수정' : '등록' }}
              </el-button>
            </template>
          </el-table-column>
          <el-table-column label="정산 상태" width="150" align="center">
            <template slot-scope="scope">
              <el-tooltip :disabled="!scope.row.payoutResultMsg" :content="scope.row.payoutResultMsg || ''" placement="top">
                <el-tag v-if="isPayoutOverdue(scope.row)" type="danger" size="small">송금 안 됨</el-tag>
                <el-tag v-else :type="statusMeta[rowStatus(scope.row)].tag" size="small">
                  {{ statusMeta[rowStatus(scope.row)].label }}
                </el-tag>
              </el-tooltip>
              <div v-if="scope.row.payoutDate" class="sub-count">지급일 {{ formatYmd(scope.row.payoutDate) }}</div>
            </template>
          </el-table-column>
          <el-table-column label="액션" width="220" align="center">
            <template slot-scope="scope">
              <template v-if="rowStatus(scope.row) === 'NONE'">
                <el-button size="mini" type="primary" plain :disabled="!isPastPeriod" @click="handleCreate(scope.row)">
                  정산서 생성
                </el-button>
              </template>
              <template v-else-if="rowStatus(scope.row) === 'PENDING' || rowStatus(scope.row) === 'FAILED'">
                <el-button
                  size="mini"
                  type="primary"
                  :disabled="!payoutApiConfigured || scope.row.payoutAccountStatus !== 'REGISTERED'"
                  @click="openPayoutDialog(scope.row)"
                >
                  {{ rowStatus(scope.row) === 'FAILED' ? '재요청' : '지급 요청' }}
                </el-button>
                <el-dropdown trigger="click" size="mini" @command="(cmd) => onRowCommand(cmd, scope.row)">
                  <el-button size="mini">더보기<i class="el-icon-arrow-down el-icon--right" /></el-button>
                  <el-dropdown-menu slot="dropdown">
                    <el-dropdown-item command="manual">수동 이체 완료 처리</el-dropdown-item>
                    <el-dropdown-item command="cancel">정산서 취소</el-dropdown-item>
                  </el-dropdown-menu>
                </el-dropdown>
              </template>
              <template v-else-if="rowStatus(scope.row) === 'REQUESTED' && isPayoutDue(scope.row)">
                <el-button size="mini" type="warning" @click="handleSync">결과 확인</el-button>
                <el-button v-if="isPayoutOverdue(scope.row)" size="mini" @click="handleMarkFailed(scope.row)">미송금 처리</el-button>
              </template>
              <template v-else-if="rowStatus(scope.row) === 'REQUESTED'">
                <el-button size="mini" @click="handleCancelPayout(scope.row)">지급 취소</el-button>
              </template>
              <template v-else-if="rowStatus(scope.row) === 'REQUESTING'">
                <el-button size="mini" type="warning" @click="handleSync">결과 확인</el-button>
                <el-button size="mini" @click="handleMarkFailed(scope.row)">미접수 처리</el-button>
              </template>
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
          <el-table-column label="지급액" width="150" align="right">
            <template slot-scope="scope">
              <strong>{{ formatWon(scope.row.totalAmount) }}</strong>
              <div v-if="totalFee(scope.row) > 0" class="sub-count">
                총 {{ formatWon(scope.row.grossAmount) }} − {{ formatWon(totalFee(scope.row)) }}
              </div>
            </template>
          </el-table-column>
          <el-table-column label="지급 계좌" min-width="170">
            <template slot-scope="scope">
              <span v-if="scope.row.payoutAccountNo">
                {{ bankName(scope.row.payoutBankCode) }} {{ scope.row.payoutAccountNo }} ({{ scope.row.payoutAccountHolder }})
              </span>
              <span v-else class="sub-count">{{ scope.row.bankName }} {{ scope.row.bankAccount }}</span>
            </template>
          </el-table-column>
          <el-table-column label="상태" width="110" align="center">
            <template slot-scope="scope">
              <el-tag :type="statusMeta[scope.row.status].tag" size="small">{{ statusMeta[scope.row.status].label }}</el-tag>
              <div v-if="scope.row.payoutMethod" class="sub-count">
                {{ scope.row.payoutMethod === 'INICIS' ? '이니시스' : '수동 이체' }}
              </div>
            </template>
          </el-table-column>
          <el-table-column label="지급일 / 완료일" width="160">
            <template slot-scope="scope">
              <div v-if="scope.row.payoutDate">지급일 {{ formatYmd(scope.row.payoutDate) }}</div>
              <div v-if="scope.row.settledAt">{{ scope.row.settledAt | parseDate }}</div>
            </template>
          </el-table-column>
          <el-table-column label="처리 결과" prop="payoutResultMsg" min-width="180" show-overflow-tooltip />
          <el-table-column label="메모" prop="adminNote" min-width="120" show-overflow-tooltip />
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
      <el-tab-pane label="정산 설정" name="config">
        <div style="max-width:620px;padding:8px 0">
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
                경기 완료 후 이 일수가 지난 매치 참가비만 정산됩니다
              </span>
            </el-form-item>

            <el-form-item label="정산 수수료율 (%)">
              <el-input-number
                v-model="configForm.feeRate"
                :min="0"
                :max="30"
                :precision="2"
                :step="0.1"
                controls-position="right"
                style="width:120px"
              />
              <div style="margin-top:4px;color:#909399;font-size:12px">
                정산서 총액에 한 번 적용하고 원 단위 미만은 버립니다 (카드 결제 수수료 보전).
              </div>
            </el-form-item>

            <el-form-item label="송금 수수료 (원)">
              <el-input-number
                v-model="configForm.transferFee"
                :min="0"
                :max="10000"
                :step="100"
                controls-position="right"
                style="width:120px"
              />
              <div style="margin-top:4px;color:#909399;font-size:12px">
                정산서 1건(송금 1회)당 떼는 금액입니다 (이니시스 지급대행 건당 수수료).<br>
                바꾼 값은 <strong>이후 새로 만드는 정산서</strong>부터 적용됩니다. 이미 만든 정산서는 그대로입니다.
              </div>
            </el-form-item>

            <el-form-item label="월별 정산 자동 실행">
              <el-switch
                v-model="configForm.autoSettleEnabled"
                active-text="사용"
                inactive-text="미사용"
              />
              <div style="margin-top:4px;color:#909399;font-size:12px">
                ON: 매월 지정일 오전 2시에 전월 정산서를 자동으로 만듭니다.
              </div>
            </el-form-item>

            <el-form-item label="정산 실행일" v-if="configForm.autoSettleEnabled">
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
                v-if="configForm.settlementDays >= configForm.autoSettleDay"
                type="warning"
                :closable="false"
                style="margin-top:8px"
                title="정산 대기 일수가 실행일보다 길면 전월 말 경기의 참가비가 다음 달 정산으로 넘어갑니다"
              />
            </el-form-item>

            <el-form-item label="이니시스 자동 지급" v-if="configForm.autoSettleEnabled">
              <el-switch
                v-model="configForm.autoPayoutEnabled"
                :disabled="!payoutApiConfigured"
                active-text="사용"
                inactive-text="미사용"
              />
              <div style="margin-top:4px;color:#909399;font-size:12px">
                ON: 정산서를 만든 직후 지급 계좌가 등록된 팀은 이니시스 지급대행으로 바로 지급 요청합니다(다음 평일 송금).<br>
                지급 계좌 미등록 팀은 '대기'로 남습니다. 결과는 하루 4번 자동 확인되어 완료/실패로 바뀝니다.
              </div>
              <el-alert
                v-if="configForm.autoPayoutEnabled"
                type="info"
                :closable="false"
                style="margin-top:8px"
                title="처음 몇 달은 OFF로 두고 '일괄 생성' 후 금액을 확인한 다음 지급 요청하는 것을 권장합니다"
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
      </el-tab-pane>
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

    <!-- 수동 이체 완료 다이얼로그 -->
    <el-dialog title="수동 이체 완료 처리" :visible.sync="completeDialogVisible" width="460px">
      <div v-if="selectedRow" style="margin-bottom:16px">
        <el-alert
          type="warning"
          :closable="false"
          title="은행에서 직접 이체를 마친 경우에만 누르세요"
          description="이 버튼은 돈을 보내지 않고 '완료'로 기록만 합니다. 이니시스 지급을 쓸 거라면 '지급 요청'을 사용하세요."
          style="margin-bottom:12px"
        />
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="팀명">{{ selectedRow.teamName }}</el-descriptions-item>
          <el-descriptions-item label="이체할 금액">
            <strong>{{ formatWon(selectedRow.totalAmount) }}</strong> ({{ selectedRow.itemCount }}건)
            <div class="sub-count">{{ feeBreakdown(selectedRow) }}</div>
          </el-descriptions-item>
          <el-descriptions-item label="앱 환불 계좌">{{ selectedRow.bankName }} {{ selectedRow.bankAccount }}</el-descriptions-item>
        </el-descriptions>
      </div>
      <el-input
        v-model="adminNote"
        type="textarea"
        :rows="2"
        placeholder="메모 (이체한 은행/일시 등)"
      />
      <span slot="footer">
        <el-button @click="completeDialogVisible = false">취소</el-button>
        <el-button type="primary" :loading="completing" @click="handleComplete">
          이체 완료로 기록
        </el-button>
      </span>
    </el-dialog>

    <!-- 이니시스 지급 요청 다이얼로그 -->
    <el-dialog title="이니시스 지급 요청" :visible.sync="payoutDialogVisible" width="480px">
      <div v-if="selectedRow">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="팀명">{{ selectedRow.teamName }}</el-descriptions-item>
          <el-descriptions-item label="정산 기간">{{ selectedRow.period }}</el-descriptions-item>
          <el-descriptions-item label="지급 금액">
            <strong style="font-size:16px">{{ formatWon(selectedRow.totalAmount) }}</strong> ({{ selectedRow.itemCount }}건)
            <div class="sub-count">{{ feeBreakdown(selectedRow) }}</div>
          </el-descriptions-item>
          <el-descriptions-item label="받는 계좌">
            {{ bankName(selectedRow.payoutBankCode) }} {{ selectedRow.payoutAccountNo }}<br>
            예금주 {{ selectedRow.payoutAccountHolder }}
          </el-descriptions-item>
        </el-descriptions>
        <el-form label-width="80px" size="small" style="margin-top:16px">
          <el-form-item label="지급일">
            <el-date-picker
              v-model="payoutDate"
              type="date"
              value-format="yyyy-MM-dd"
              :picker-options="payoutPickerOptions"
              style="width:180px"
            />
            <div class="sub-count">익일지급 — 내일 이후 평일만 가능 (공휴일이면 이니시스가 거절 → 다른 날로 재요청)</div>
          </el-form-item>
          <el-form-item label="메모">
            <el-input v-model="adminNote" placeholder="선택" />
          </el-form-item>
        </el-form>
        <el-checkbox v-model="payoutConfirmed">
          금액 {{ formatWon(selectedRow.totalAmount) }}과 받는 계좌를 확인했습니다
        </el-checkbox>
      </div>
      <span slot="footer">
        <el-button @click="payoutDialogVisible = false">취소</el-button>
        <el-button type="primary" :loading="payoutRequesting" :disabled="!payoutConfirmed || !payoutDate" @click="handlePayout">
          지급 요청
        </el-button>
      </span>
    </el-dialog>

    <!-- 지급 계좌(이니시스 서브몰) 다이얼로그 -->
    <el-dialog :title="`${accountForm.teamName || ''} 지급 계좌`" :visible.sync="accountDialogVisible" width="560px">
      <div v-loading="accountLoading">
        <el-alert
          v-if="accountForm.status"
          :type="accountMeta[accountForm.status].tag === 'success' ? 'success' : 'warning'"
          :closable="false"
          :title="`${accountMeta[accountForm.status].label}${accountForm.resultMsg ? ' — ' + accountForm.resultMsg : ''}`"
          :description="accountForm.mallId ? `이니시스 판매자ID ${accountForm.mallId}` : ''"
          style="margin-bottom:12px"
        />
        <el-alert
          v-else
          type="info"
          :closable="false"
          title="팀 운영자 정보로 미리 채웠습니다 — 실제 예금주·계좌와 일치하는지 확인 후 저장하세요"
          :description="`앱에 등록된 환불 계좌: ${accountForm.teamRefundBankName || '-'} ${accountForm.teamRefundBankAccount || ''}`"
          style="margin-bottom:12px"
        />
        <el-form :model="accountForm" label-width="110px" size="small">
          <el-form-item label="은행" required>
            <el-select v-model="accountForm.bankCode" filterable placeholder="은행 선택" style="width:220px">
              <el-option v-for="b in banks" :key="b.code" :label="`${b.name} (${b.code})`" :value="b.code" />
            </el-select>
          </el-form-item>
          <el-form-item label="계좌번호" required>
            <el-input v-model="accountForm.accountNo" placeholder="숫자만" />
          </el-form-item>
          <el-form-item label="예금주명" required>
            <el-input v-model="accountForm.accountHolder" placeholder="통장에 표시된 이름 그대로" />
          </el-form-item>
          <el-form-item label="대표자명" required>
            <el-input v-model="accountForm.bossName" />
          </el-form-item>
          <el-form-item label="생년월일" required>
            <el-input v-model="accountForm.birthDate" placeholder="yyyyMMdd" maxlength="8" />
          </el-form-item>
          <el-form-item label="휴대전화" required>
            <el-input v-model="accountForm.phone" placeholder="숫자만" />
          </el-form-item>
          <el-form-item label="이메일" required>
            <el-input v-model="accountForm.email" />
          </el-form-item>
          <el-form-item label="상호명">
            <el-input v-model="accountForm.companyName" placeholder="비우면 팀명" />
          </el-form-item>
          <el-form-item label="사업자번호">
            <el-input v-model="accountForm.businessNo" placeholder="선택 · 숫자 10자리" />
          </el-form-item>
        </el-form>
        <div class="sub-count">저장하면 이니시스에 서브몰 등록(최초) 또는 수정 요청이 바로 전송됩니다. 등록 성공 후 지급 요청이 가능합니다.</div>
      </div>
      <span slot="footer">
        <el-button v-if="accountForm.mallId" size="small" :loading="amlLoading" style="float:left" @click="handleAml">
          AML 상태 조회
        </el-button>
        <el-button @click="accountDialogVisible = false">닫기</el-button>
        <el-button type="primary" :loading="accountSaving" @click="handleSaveAccount">저장 + 이니시스 등록</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script lang="ts">
import { Component, Vue } from 'vue-property-decorator';
import {
  getMonthlySummary, getModalItems, getDetailItems, getItemStats,
  getSettlementHistory, getSettlementConfig, updateSettlementConfig,
  createSettlement, completeSettlement, cancelSettlement, runMonthlyBatch,
  requestPayout, cancelPayout, markPayoutFailed, syncPayoutResults, getPayoutBalance,
  getPayoutAccount, savePayoutAccount, getAmlStatus,
} from '@/api/settlement';

interface MonthlySummary {
  teamUid: string
  teamName: string
  ownerUid: string
  bankName: string
  bankAccount: string
  grossAmount: number
  feeRate: number | null
  feeAmount: number
  transferFee: number
  totalAmount: number
  itemCount: number
  matchAmount: number
  matchCount: number
  monthlyFeeAmount: number
  monthlyFeeCount: number
  joinFeeAmount: number
  joinFeeCount: number
  sponsorshipAmount: number
  sponsorshipCount: number
  period: string
  alreadySettled: boolean
  settlementUid: string | null
  status: string | null
  payoutDate: string | null
  payoutResultCode: string | null
  payoutResultMsg: string | null
  payoutAccountStatus: string | null
  payoutBankCode: string | null
  payoutAccountNo: string | null
  payoutAccountHolder: string | null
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
  {
    value: 'SPONSORSHIP', label: '광고비', tag: 'danger', amountKey: 'sponsorshipAmount', countKey: 'sponsorshipCount',
  },
];

// el-table sort-change(prop + order) → 백엔드 orderBy
const ORDER_BY: Record<string, string> = {
  'createdDate:ascending': 'DATE_ASC',
  'createdDate:descending': 'DATE_DESC',
  'amount:ascending': 'AMOUNT_ASC',
  'amount:descending': 'AMOUNT_DESC',
};

// 백엔드 Settlement.SettlementStatus — NONE은 정산서가 아직 없는 행(화면 전용)
const STATUS_META: Record<string, { label: string, tag: string }> = {
  NONE: { label: '정산서 없음', tag: 'info' },
  PENDING: { label: '지급 대기', tag: 'warning' },
  REQUESTING: { label: '확인 필요', tag: 'danger' },
  REQUESTED: { label: '송금 예정', tag: '' },
  FAILED: { label: '지급 실패', tag: 'danger' },
  COMPLETED: { label: '완료', tag: 'success' },
};

// 백엔드 TeamPayoutAccount.RegisterStatus
const ACCOUNT_META: Record<string, { label: string, tag: string }> = {
  NOT_REGISTERED: { label: '미등록', tag: 'info' },
  REGISTERED: { label: '등록됨', tag: 'success' },
  FAILED: { label: '등록 실패', tag: 'danger' },
};

// 이니시스 지급대행(AML) 은행코드 — 백엔드 SettlementPayoutService.BANK_CODES와 같은 목록
const BANKS = [
  ['002', '산업은행'], ['003', '기업은행'], ['004', '국민은행'], ['007', '수협은행'], ['011', 'NH농협은행'],
  ['020', '우리은행'], ['023', 'SC제일은행'], ['027', '한국씨티은행'], ['031', 'iM뱅크'], ['032', '부산은행'],
  ['034', '광주은행'], ['035', '제주은행'], ['037', '전북은행'], ['039', '경남은행'], ['045', '새마을금고'],
  ['048', '신협'], ['050', '저축은행'], ['064', '산림조합'], ['071', '우체국'], ['081', '하나은행'],
  ['088', '신한은행'], ['089', '케이뱅크'], ['090', '카카오뱅크'], ['092', '토스뱅크'],
  ['209', '유안타증권'], ['218', 'KB증권'], ['227', '다올투자증권'], ['238', '미래에셋증권'], ['240', '삼성증권'],
  ['243', '한국투자증권'], ['247', 'NH투자증권'], ['261', '교보증권'], ['262', 'iM증권'], ['263', '현대차증권'],
  ['264', '키움증권'], ['265', 'LS증권'], ['266', 'SK증권'], ['267', '대신증권'], ['269', '한화투자증권'],
  ['270', '하나증권'], ['271', '토스증권'], ['278', '신한투자증권'], ['279', 'DB금융투자'], ['280', '유진투자증권'],
  ['287', '메리츠증권'],
].map(([code, name]) => ({ code, name }));

// 앱 환불계좌 은행명(자유 입력)으로 은행코드 추정 — 계좌 등록 폼 기본값용
function guessBankCode(name?: string | null): string {
  if (!name) return '';
  const normalized = name.replace(/\s|은행|뱅크/g, '');
  const found = BANKS.find((b) => {
    const n = b.name.replace(/\s|은행|뱅크/g, '');
    return n && (normalized.includes(n) || n.includes(normalized));
  });
  return found ? found.code : '';
}

function emptyAccountForm() {
  return {
    teamUid: '',
    teamName: '',
    mallId: '',
    status: '' as string,
    resultMsg: '',
    teamRefundBankName: '',
    teamRefundBankAccount: '',
    companyName: '',
    businessNo: '',
    bossName: '',
    accountHolder: '',
    bankCode: '',
    accountNo: '',
    phone: '',
    email: '',
    birthDate: '',
  };
}

interface HistoryResponse {
  uid: string
  teamUid: string
  teamName: string
  bankName: string
  bankAccount: string
  grossAmount: number
  feeRate: number | null
  feeAmount: number
  transferFee: number
  totalAmount: number
  itemCount: number
  period: string
  status: string
  settledAt: string
  adminNote: string
  createdDate: string
  payoutMethod: string | null
  payoutBankCode: string | null
  payoutAccountNo: string | null
  payoutAccountHolder: string | null
  payoutDate: string | null
  payoutResultMsg: string | null
}

@Component({ name: 'SettlementIndex' })
export default class SettlementIndex extends Vue {
  activeTab = 'monthly'

  itemTypes = ITEM_TYPES

  statusMeta = STATUS_META

  accountMeta = ACCOUNT_META

  banks = BANKS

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
  configForm = {
    settlementDays: 3,
    autoSettleEnabled: false,
    autoSettleDay: 10,
    autoPayoutEnabled: false,
    feeRate: 3.2,
    transferFee: 500,
    description: '',
  }
  configSaving = false

  // 이니시스 지급대행
  payoutApiConfigured = false
  batchRunning = false
  syncing = false
  balance: number | null = null
  balanceError = ''
  balanceLoading = false

  payoutDialogVisible = false
  payoutDate = ''
  payoutConfirmed = false
  payoutRequesting = false

  accountDialogVisible = false
  accountLoading = false
  accountSaving = false
  amlLoading = false
  accountForm = emptyAccountForm()

  // 지급일 — 내일 이후 평일만 선택 가능
  payoutPickerOptions = {
    disabledDate(date: Date) {
      const tomorrow = new Date();
      tomorrow.setHours(0, 0, 0, 0);
      tomorrow.setDate(tomorrow.getDate() + 1);
      return date < tomorrow || date.getDay() === 0 || date.getDay() === 6;
    },
  }

  // ── 계산값 ─────────────────────────────

  // 월별 필터는 화면에서 처리 — 한 달치 팀 목록이라 전부 받아도 작다
  get filteredMonthlySummary(): MonthlySummary[] {
    const keyword = this.monthlyTeamName.trim();
    const type = ITEM_TYPES.find((t) => t.value === this.monthlyItemType);
    return this.monthlySummary.filter((row) => {
      if (keyword && !(row.teamName || '').includes(keyword)) return false;
      if (this.monthlyStatus && this.rowStatus(row) !== this.monthlyStatus) return false;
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

  // 끝난 달만 정산서를 만들 수 있다 (백엔드 createSettlement와 같은 규칙)
  get isPastPeriod(): boolean {
    const now = new Date();
    const current = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
    return !!this.monthlyPeriod && this.monthlyPeriod < current;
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
    // 정산은 끝난 달 기준이라 기본값은 지난달
    const prev = new Date();
    prev.setDate(1);
    prev.setMonth(prev.getMonth() - 1);
    this.monthlyPeriod = `${prev.getFullYear()}-${String(prev.getMonth() + 1).padStart(2, '0')}`;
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
      this.settlementDays = d.settlementDays ?? 3;
      this.payoutApiConfigured = !!d.payoutApiConfigured;
      this.configForm = {
        settlementDays: d.settlementDays ?? 3,
        autoSettleEnabled: !!d.autoSettleEnabled,
        autoSettleDay: d.autoSettleDay || 10,
        autoPayoutEnabled: !!d.autoPayoutEnabled,
        feeRate: Number(d.feeRate ?? 0),
        transferFee: Number(d.transferFee ?? 0),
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
    } catch (e: any) {
      this.$message.error(this.errMsg(e, '저장 실패'));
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

  rowStatus(row: MonthlySummary): string {
    return row.status || 'NONE';
  }

  /** 오늘 yyyyMMdd (KST 브라우저 기준) */
  todayYmd(): string {
    const d = new Date();
    return `${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}${String(d.getDate()).padStart(2, '0')}`;
  }

  /** 송금 예정 건의 지급일이 오늘이거나 지남 — 취소 불가, 송금 안 됐으면 미송금 처리 */
  isPayoutDue(row: MonthlySummary): boolean {
    return row.status === 'REQUESTED' && !!row.payoutDate && row.payoutDate <= this.todayYmd();
  }

  /** 지급일이 지났는데 아직 송금 예정 — 잔액 부족 등으로 송금되지 않은 것 */
  isPayoutOverdue(row: MonthlySummary): boolean {
    return row.status === 'REQUESTED' && !!row.payoutDate && row.payoutDate < this.todayYmd();
  }

  bankName(code?: string | null): string {
    return BANKS.find((b) => b.code === code)?.name || code || '';
  }

  formatYmd(ymd?: string | null): string {
    return ymd && ymd.length === 8 ? `${ymd.slice(0, 4)}-${ymd.slice(4, 6)}-${ymd.slice(6)}` : (ymd || '');
  }

  errMsg(e: any, fallback: string): string {
    return e?.response?.data?.message || fallback;
  }

  formatWon(value: number | null | undefined): string {
    return `${Number(value || 0).toLocaleString()}원`;
  }

  get feeRateText(): string {
    return String(Number(this.configForm.feeRate || 0));
  }

  // 수수료율로 뗀 금액 + 송금 수수료
  totalFee(row: { feeAmount?: number, transferFee?: number }): number {
    return Number(row.feeAmount || 0) + Number(row.transferFee || 0);
  }

  // "총 25,000원 − 수수료 800원(3.2%) − 송금 수수료 500원" — 수수료 도입 전 정산서는 빈 문자열
  feeBreakdown(row: { grossAmount?: number, feeRate?: number | null, feeAmount?: number, transferFee?: number }): string {
    if (!this.totalFee(row)) return '';
    const parts = [`총 ${this.formatWon(row.grossAmount)}`];
    if (row.feeAmount) parts.push(`수수료 ${this.formatWon(row.feeAmount)}(${Number(row.feeRate || 0)}%)`);
    if (row.transferFee) parts.push(`송금 수수료 ${this.formatWon(row.transferFee)}`);
    return parts.join(' − ');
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
      if (col.property === 'totalFee') {
        return `−${this.formatWon(data.reduce((sum, row) => sum + this.totalFee(row), 0))}`;
      }
      if (['totalAmount', 'grossAmount'].includes(col.property) || ITEM_TYPES.some((t) => t.amountKey === col.property)) {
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

  // ── 정산서 / 지급 ──────────────────────────

  refreshAll() {
    this.fetchMonthlySummary();
    this.fetchHistory();
  }

  async handleCreate(row: MonthlySummary) {
    try {
      await this.$confirm(
        `${row.teamName} ${this.monthlyPeriod} 정산서를 만듭니다. 금액은 지금 시점의 정산 대상 합계로 확정됩니다.`,
        '정산서 생성',
        { type: 'info' },
      );
    } catch (e) { return; }
    try {
      await createSettlement({ teamUid: row.teamUid, period: this.monthlyPeriod });
      this.$message.success('정산서를 만들었습니다');
      this.refreshAll();
    } catch (e: any) {
      this.$message.error(this.errMsg(e, '정산서 생성 실패'));
    }
  }

  async handleBatch(withPayout: boolean) {
    if (!this.isPastPeriod) {
      this.$message.warning('끝난 달만 정산할 수 있습니다');
      return;
    }
    const msg = withPayout
      ? `${this.monthlyPeriod} 정산서를 일괄 생성하고, 지급 계좌가 등록된 팀은 이니시스 지급 요청까지 합니다(다음 평일 송금). 진행할까요?`
      : `${this.monthlyPeriod} 정산서가 없는 팀의 정산서를 일괄 생성합니다. 지급 요청은 하지 않습니다.`;
    try {
      await this.$confirm(msg, withPayout ? '일괄 생성 + 지급 요청' : '정산서 일괄 생성', { type: withPayout ? 'warning' : 'info' });
    } catch (e) { return; }
    this.batchRunning = true;
    try {
      const res: any = await runMonthlyBatch(this.monthlyPeriod, withPayout);
      const r = res.data || {};
      this.$alert(
        `생성 ${r.created}건 · 건너뜀 ${r.skipped}건${withPayout ? ` · 지급요청 ${r.payoutRequested}건 · 실패/확인필요 ${r.payoutFailed}건` : ''}`,
        '처리 결과',
      );
      this.refreshAll();
    } catch (e: any) {
      this.$message.error(this.errMsg(e, '일괄 처리 실패'));
    } finally {
      this.batchRunning = false;
    }
  }

  async handleSync() {
    this.syncing = true;
    try {
      const res: any = await syncPayoutResults();
      const r = res.data || {};
      const overdue = r.overdue ? ` (그중 지급일 지나고 송금 안 됨 ${r.overdue}건)` : '';
      this.$message.success(`확인 ${r.checked}건 — 완료 ${r.completed} · 실패 ${r.failed} · 대기 ${r.waiting}${overdue}`);
      this.refreshAll();
    } catch (e: any) {
      this.$message.error(this.errMsg(e, '송금결과 확인 실패'));
    } finally {
      this.syncing = false;
    }
  }

  async fetchBalance() {
    this.balanceLoading = true;
    this.balanceError = '';
    try {
      const res: any = await getPayoutBalance();
      const d = res.data || {};
      if (d.totalAmt !== undefined && d.totalAmt !== null) {
        this.balance = Number(d.totalAmt);
      } else {
        this.balance = null;
        this.balanceError = `[${d.code}] ${d.msg}`;
      }
    } catch (e: any) {
      this.balance = null;
      this.balanceError = this.errMsg(e, '조회 실패');
    } finally {
      this.balanceLoading = false;
    }
  }

  onRowCommand(cmd: string, row: MonthlySummary) {
    if (cmd === 'manual') this.openCompleteDialog(row);
    if (cmd === 'cancel') this.handleCancelSettlement(row);
  }

  async handleCancelSettlement(row: MonthlySummary) {
    try {
      await this.$confirm(
        `${row.teamName} ${row.period} 정산서를 취소합니다. 담긴 결제 건은 다음 정산서로 이월됩니다.`,
        '정산서 취소',
        { type: 'warning' },
      );
    } catch (e) { return; }
    try {
      await cancelSettlement(row.settlementUid!);
      this.$message.success('정산서를 취소했습니다');
      this.refreshAll();
    } catch (e: any) {
      this.$message.error(this.errMsg(e, '취소 실패'));
    }
  }

  openPayoutDialog(row: MonthlySummary) {
    this.selectedRow = row;
    this.adminNote = '';
    this.payoutConfirmed = false;
    // 기본 지급일: 다음 평일
    const d = new Date();
    do { d.setDate(d.getDate() + 1); } while (d.getDay() === 0 || d.getDay() === 6);
    this.payoutDate = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
    this.payoutDialogVisible = true;
  }

  async handlePayout() {
    if (!this.selectedRow || !this.selectedRow.settlementUid) return;
    this.payoutRequesting = true;
    try {
      const res: any = await requestPayout(this.selectedRow.settlementUid, {
        payoutDate: this.payoutDate,
        adminNote: this.adminNote || undefined,
      });
      const r = res.data || {};
      if (r.status === 'REQUESTED') {
        this.$message.success(`이니시스에 지급 요청이 접수되었습니다 (지급일 ${this.formatYmd(r.payoutDate)})`);
      } else if (r.status === 'REQUESTING') {
        this.$alert(r.payoutResultMsg || '응답을 확인하지 못했습니다', '확인 필요 — 재요청하지 마세요', { type: 'warning' });
      } else {
        this.$alert(`[${r.payoutResultCode}] ${r.payoutResultMsg}`, '이니시스가 지급 요청을 거절했습니다', { type: 'error' });
      }
      this.payoutDialogVisible = false;
      this.refreshAll();
    } catch (e: any) {
      if (e?.code === 'ECONNABORTED') {
        // 화면 timeout — 서버는 계속 처리 중일 수 있으므로 다시 누르지 않게 안내
        this.$alert('응답이 늦어 화면에서 기다리지 못했습니다. 다시 누르지 말고 잠시 후 새로고침해 상태를 확인하세요.', '확인 필요', { type: 'warning' });
        this.payoutDialogVisible = false;
        this.refreshAll();
      } else {
        this.$message.error(this.errMsg(e, '지급 요청 실패'));
      }
    } finally {
      this.payoutRequesting = false;
    }
  }

  async handleCancelPayout(row: MonthlySummary) {
    try {
      await this.$confirm(`${row.teamName} 지급 요청(지급일 ${this.formatYmd(row.payoutDate)})을 이니시스에서 취소합니다.`, '지급 취소', { type: 'warning' });
    } catch (e) { return; }
    try {
      await cancelPayout(row.settlementUid!);
      this.$message.success('지급 요청을 취소했습니다 — 정산서는 지급 대기로 돌아갑니다');
      this.refreshAll();
    } catch (e: any) {
      this.$message.error(this.errMsg(e, '지급 취소 실패'));
    }
  }

  async handleMarkFailed(row: MonthlySummary) {
    const unremitted = row.status === 'REQUESTED';
    try {
      await this.$confirm(
        unremitted
          ? `지급일(${this.formatYmd(row.payoutDate)})이 됐는데 송금되지 않은 요청입니다(잔액 부족 등). 이니시스 송금결과를 확인한 뒤 실패로 돌립니다(그 후 다른 지급일로 재요청 가능).`
          : '이니시스 응답을 받지 못한 요청입니다. 지급일 전이면 이니시스에 삭제를 보내 확인한 뒤 실패로 돌립니다(그 후 재요청 가능).',
        unremitted ? '미송금 처리' : '미접수 처리',
        { type: 'warning' },
      );
    } catch (e) { return; }
    try {
      await markPayoutFailed(row.settlementUid!, false);
      this.$message.success('실패로 전환했습니다 — 다른 지급일로 재요청할 수 있습니다');
      this.refreshAll();
    } catch (e: any) {
      const msg = this.errMsg(e, '처리 실패');
      if (!msg.includes('강제 실패 처리')) {
        this.$message.error(msg);
        return;
      }
      // 자동으로 판단할 수 없음 — 이니시스에 직접 확인한 관리자만 강제 처리
      try {
        const word = unremitted ? '미송금 확인' : '미접수 확인';
        const guide = unremitted
          ? '이 건이 송금되지 않고 종료됐다(잔액을 채워도 나중에 자동 송금되지 않는다)'
          : '이 건이 접수되지 않았다';
        await this.$prompt(
          `${msg}\n\n이니시스(1588-4954)에 ${guide}는 것을 확인했다면 아래에 "${word}"을 입력하세요. 잘못 처리하면 이중 지급될 수 있습니다.`,
          '강제 실패 처리',
          { inputPattern: new RegExp(`^${word}$`), inputErrorMessage: `"${word}"을 정확히 입력하세요`, type: 'error' },
        );
      } catch (e2) { return; }
      try {
        await markPayoutFailed(row.settlementUid!, true, unremitted ? '이니시스 미송금 종료 확인' : '이니시스 미접수 확인');
        this.$message.success('실패로 전환했습니다');
        this.refreshAll();
      } catch (e3: any) {
        this.$message.error(this.errMsg(e3, '처리 실패'));
      }
    }
  }

  // ── 수동 이체 완료 ────────────────────────

  openCompleteDialog(row: MonthlySummary) {
    this.selectedRow = row;
    this.adminNote = '';
    this.completeDialogVisible = true;
  }

  async handleComplete() {
    if (!this.selectedRow || !this.selectedRow.settlementUid) return;
    this.completing = true;
    try {
      await completeSettlement(this.selectedRow.settlementUid, { adminNote: this.adminNote });
      this.$message.success('수동 이체 완료로 기록했습니다');
      this.completeDialogVisible = false;
      this.refreshAll();
    } catch (e: any) {
      this.$message.error(this.errMsg(e, '정산 처리 실패'));
    } finally {
      this.completing = false;
    }
  }

  // ── 지급 계좌 ──────────────────────────────

  async openAccountDialog(row: MonthlySummary) {
    this.accountForm = { ...emptyAccountForm(), teamUid: row.teamUid, teamName: row.teamName };
    this.accountDialogVisible = true;
    this.accountLoading = true;
    try {
      const res: any = await getPayoutAccount(row.teamUid);
      const d = res.data || {};
      this.accountForm = {
        ...emptyAccountForm(),
        ...Object.fromEntries(Object.entries(d).filter(([, v]) => v !== null && v !== undefined)),
        teamUid: row.teamUid,
        status: d.saved ? d.status : '',
        bankCode: d.bankCode || guessBankCode(d.teamRefundBankName),
      } as any;
    } catch (e: any) {
      this.$message.error(this.errMsg(e, '지급 계좌 조회 실패'));
    } finally {
      this.accountLoading = false;
    }
  }

  async handleSaveAccount() {
    const f = this.accountForm;
    this.accountSaving = true;
    try {
      const res: any = await savePayoutAccount(f.teamUid, {
        companyName: f.companyName,
        businessNo: f.businessNo,
        bossName: f.bossName,
        accountHolder: f.accountHolder,
        bankCode: f.bankCode,
        accountNo: f.accountNo,
        phone: f.phone,
        email: f.email,
        birthDate: f.birthDate,
      });
      const d = res.data || {};
      if (d.status === 'REGISTERED') {
        this.$message.success('이니시스 서브몰 등록이 완료되었습니다');
        this.accountDialogVisible = false;
      } else {
        this.accountForm = {
          ...this.accountForm, status: d.status, resultMsg: d.resultMsg, mallId: d.mallId,
        };
        this.$message.error(`이니시스 등록 실패: ${d.resultMsg || d.resultCode || ''}`);
      }
      this.fetchMonthlySummary();
    } catch (e: any) {
      this.$message.error(this.errMsg(e, '저장 실패'));
    } finally {
      this.accountSaving = false;
    }
  }

  async handleAml() {
    this.amlLoading = true;
    try {
      const res: any = await getAmlStatus(this.accountForm.teamUid);
      const d = res.data || {};
      const AML: Record<string, string> = {
        B: '심사보류', F: '경과', G: '심사중', I: '진행중', N: '대기', Y: '심사완료',
      };
      this.$alert(
        d.amlExmnYn
          ? `심사상태: ${AML[d.amlExmnYn] || d.amlExmnYn} / 인증: ${d.amlAuthExpiredYn === 'N' ? '만료' : '정상'} / 유효기간 ${d.amlReExecFromDt || ''}~${d.amlReExecToDt || ''}`
          : `[${d.code}] ${d.msg}`,
        'AML 상태',
      );
    } catch (e: any) {
      this.$message.error(this.errMsg(e, 'AML 상태 조회 실패'));
    } finally {
      this.amlLoading = false;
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

.payout-bar {
  margin: 8px 0 4px;
  padding: 10px 12px;
  border: 1px dashed #dcdfe6;
  border-radius: 6px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.payout-balance {
  margin-left: auto;
  font-size: 13px;
  color: #606266;
}

.rule-panel {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  gap: 10px;
  margin: 10px 0 14px;
}

.rule-card {
  text-align: left; // 화면 공통 스타일이 가운데 정렬이라 본문은 왼쪽으로 되돌린다 (제목만 가운데)
  background: #f5f8ff;
  border: 1px solid #d9e3ff;
  border-radius: 8px;
  padding: 12px 14px;
}

.rule-card__title {
  text-align: center;
  margin: 0 0 8px;
  font-size: 13px;
  font-weight: 700;
  color: #1d3b9a;
}

.rule-card__note {
  margin: 8px 0 0;
  font-size: 12px;
  color: #606266;
}

.rule-formula {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-start;
  align-items: center;
  gap: 6px;
  margin: 0;
  font-size: 14px;
  color: #303133;
}

.rule-formula__op {
  color: #909399;
  font-weight: 700;
}

.rule-formula__result {
  padding: 2px 8px;
  border-radius: 4px;
  background: #1d3b9a;
  color: #fff;
  font-weight: 700;
}

.rule-list {
  margin: 0;
  padding-left: 16px;
  font-size: 13px;
  line-height: 1.9;
  color: #303133;
}

.filter-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
}
</style>
