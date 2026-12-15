<template>
  <div class="match-detail-page">
    <!-- Header -->
    <div class="header">
      <button class="back-button" @click="goBack">
        <i class="el-icon-arrow-left"></i>
      </button>
      <span class="header-title">매치 상세보기</span>
      <div class="header-right-placeholder"></div>
    </div>

    <!-- Loading State -->
    <div v-if="isLoading" class="loading-container">
      <i class="el-icon-loading"></i>
      <p>불러오는 중...</p>
    </div>

    <!-- Error State -->
    <div v-else-if="error" class="error-container">
      <el-alert
        :title="error"
        type="error"
        show-icon
        :closable="false"
      />
      <el-button
        size="small"
        type="primary"
        style="margin-top: 16px;"
        @click="loadDetail"
      >
        다시 시도
      </el-button>
    </div>

    <!-- Content -->
    <div v-else class="detail-content">
      <!-- Hero Section: Stadium Image + Badges -->
      <div class="hero-section">
        <div class="hero-image">
          <img
            :src="stadiumImage"
            alt="구장 이미지"
            @error="handleImageError"
          >
          <div class="hero-overlay"></div>
        </div>
        <div class="hero-badges">
          <span class="badge badge--type">{{ matchTypeBadge }}</span>
          <span
            v-if="matchFormatBadge"
            class="badge badge--format"
          >{{ matchFormatBadge }}</span>
        </div>
      </div>

      <!-- Date / Stadium / Fee Card -->
      <div class="info-card">
        <div class="info-row">
          <i class="el-icon-date"></i>
          <span>{{ formattedDateTime }}</span>
        </div>
        <div
          v-if="detailType === 'league' && detailData && detailData.round"
          class="info-row"
        >
          <i class="el-icon-trophy"></i>
          <span>{{ detailData.round }}회차</span>
        </div>
        <div class="info-row">
          <i class="el-icon-location-outline"></i>
          <span class="stadium-name-text">{{ stadiumName }}</span>
        </div>
        <div
          v-if="stadiumAddress"
          class="info-row info-row--sub"
        >
          <span>{{ stadiumAddress }}</span>
        </div>
        <div
          v-if="displayFee !== null"
          class="info-row info-row--fee"
        >
          <span class="fee-value">{{ displayFee === 0 ? '무료' : `${displayFee.toLocaleString()}원` }}</span>
          <span class="fee-label">/ {{ feeLabel }}</span>
          <span
            v-if="statusBadge"
            class="status-chip"
            :class="statusBadgeClass"
          >{{ statusBadge }}</span>
        </div>
      </div>

      <!-- =============== 리그 매치 =============== -->
      <template v-if="detailType === 'league'">
        <!-- 팀 정보 -->
        <div class="section-block">
          <h3 class="section-title">팀 정보</h3>
          <div class="versus-row">
            <div class="versus-team">
              <img
                :src="homeTeamLogo | thumb"
                alt="홈팀"
                class="versus-logo"
              >
              <span class="versus-name">{{ homeTeamName }}</span>
            </div>
            <div class="versus-vs">
              <template v-if="homeScore !== null && awayScore !== null">
                {{ homeScore }} : {{ awayScore }}
              </template>
              <template v-else>VS</template>
              <div
                v-if="isAdmin && detailData && detailData.status !== 'COMPLETED' && detailData.status !== 'CANCELLED'"
                style="margin-top:8px"
              >
                <el-button
                  size="small"
                  type="primary"
                  @click="showLeagueResultModal = true"
                >
                  결과 입력
                </el-button>
              </div>
              <div
                v-else-if="isAdmin && detailData && detailData.status === 'COMPLETED'"
                style="margin-top:8px"
              >
                <el-button
                  size="small"
                  @click="openLeagueResultEdit"
                >
                  결과 수정
                </el-button>
              </div>
              <div
                v-if="showManagerScoreInput"
                style="margin-top:8px"
              >
                <el-button
                  size="small"
                  type="warning"
                  @click="openManagerScoreModal"
                >
                  {{ detailData && detailData.myTeamSubmitted ? '점수 수정' : '점수 입력' }}
                </el-button>
              </div>
            </div>
            <div class="versus-team">
              <img
                :src="awayTeamLogo | thumb"
                alt="원정팀"
                class="versus-logo"
              >
              <span class="versus-name">{{ awayTeamName }}</span>
            </div>
          </div>
        </div>

        <!-- 홈팀 정보 -->
        <div class="section-block">
          <h3 class="section-title">{{ homeTeamName }}</h3>
          <div class="info-list">
            <div class="info-list-item">
              <span class="info-list-label">- 팀 명</span>
              <span class="info-list-value">{{ homeTeamName }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 홈 구장</span>
              <span class="info-list-value">{{ detailData && detailData.homeTeamHomeStadium || '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 팀 회원수</span>
              <span class="info-list-value">{{ detailData && detailData.homeTeamMemberCount ? detailData.homeTeamMemberCount + '명' : '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 평균 나이</span>
              <span class="info-list-value">{{ detailData && detailData.homeTeamAverageAge ? Math.round(detailData.homeTeamAverageAge) + '세' : '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 경기 전적 (전체)</span>
              <span class="info-list-value">{{ homeTeamTotalRecord }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 리그 전적</span>
              <span class="info-list-value">{{ homeTeamLeagueRecord }}</span>
            </div>
          </div>
        </div>

        <!-- 원정팀 정보 -->
        <div class="section-block">
          <h3 class="section-title">{{ awayTeamName }}</h3>
          <div class="info-list">
            <div class="info-list-item">
              <span class="info-list-label">- 팀 명</span>
              <span class="info-list-value">{{ awayTeamName }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 홈 구장</span>
              <span class="info-list-value">{{ detailData && detailData.awayTeamHomeStadium || '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 팀 회원수</span>
              <span class="info-list-value">{{ detailData && detailData.awayTeamMemberCount ? detailData.awayTeamMemberCount + '명' : '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 평균 나이</span>
              <span class="info-list-value">{{ detailData && detailData.awayTeamAverageAge ? Math.round(detailData.awayTeamAverageAge) + '세' : '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 경기 전적 (전체)</span>
              <span class="info-list-value">{{ awayTeamTotalRecord }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 리그 전적</span>
              <span class="info-list-value">{{ awayTeamLeagueRecord }}</span>
            </div>
          </div>
        </div>
      </template>

      <!-- =============== 친선 경기 =============== -->
      <template v-if="detailType === 'friendly'">
        <!-- 매치 정보 -->
        <div class="section-block">
          <h3 class="section-title">매치 정보</h3>
          <div class="match-host-card">
            <img
              :src="hostTeamLogo | thumb"
              alt="주최팀"
              class="host-logo"
            >
            <div class="host-info">
              <span class="host-name">{{ hostTeamName }}</span>
              <span
                v-if="hostMannerScore"
                class="host-manner"
              >매너 {{ hostMannerScore }}점</span>
            </div>
          </div>
          <div class="info-list">
            <div class="info-list-item">
              <span class="info-list-label">- 성별</span>
              <span class="info-list-value">{{ genderText || '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 연령대</span>
              <span class="info-list-value">{{ ageGroupsText || '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 경기 시간</span>
              <span class="info-list-value">{{ durationText }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 매너 점수</span>
              <span class="info-list-value">{{ hostMannerScore || '-' }}점</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 리그 등급</span>
              <span class="info-list-value">{{ leagueRankingText }}</span>
            </div>
          </div>
        </div>
      </template>

      <!-- =============== 자유(소셜) 경기 =============== -->
      <template v-if="detailType === 'free'">
        <!-- 매치 정보 -->
        <div class="section-block">
          <h3 class="section-title">매치 정보</h3>
          <div class="match-host-card">
            <div class="host-avatar-circle">
              <img
                :src="hostTeamLogo | thumb"
                alt="주최자"
                class="host-logo"
              >
            </div>
            <div class="host-info">
              <span class="host-name">{{ hostTeamName }}</span>
            </div>
          </div>
          <div class="info-list">
            <div class="info-list-item">
              <span class="info-list-label">- 성별</span>
              <span class="info-list-value">{{ genderText || '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 연령대</span>
              <span class="info-list-value">{{ ageGroupsText || '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 경기 시간</span>
              <span class="info-list-value">{{ durationText }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 필드/골키퍼</span>
              <span class="info-list-value">{{ positionLabel }}</span>
            </div>
          </div>
        </div>
      </template>

      <!-- =============== 게스트 모집 =============== -->
      <template v-if="detailType === 'guest'">
        <!-- 모집 팀 정보 (2026-12-15) -->
        <div class="section-block">
          <h3 class="section-title">팀 정보</h3>
          <div class="match-host-card">
            <img
              :src="hostTeamLogo | thumb"
              alt="모집팀"
              class="host-logo"
            >
            <div class="host-info">
              <span class="host-name">{{ hostTeamName }}</span>
              <span class="host-manner">매너 {{ hostMannerScore ? hostMannerScore + '점' : '0.0점' }}</span>
            </div>
          </div>
          <div class="info-list">
            <div class="info-list-item">
              <span class="info-list-label">- 활동 지역</span>
              <span class="info-list-value">{{ detailData && detailData.teamRegion || '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 홈 구장</span>
              <span class="info-list-value">{{ detailData && detailData.teamHomeStadium || '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 팀 회원수</span>
              <span class="info-list-value">{{ detailData && detailData.teamMemberCount ? detailData.teamMemberCount + '명' : '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 평균 나이</span>
              <span class="info-list-value">{{ detailData && detailData.teamAverageAge ? detailData.teamAverageAge + '세' : '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 팀 성별</span>
              <span class="info-list-value">{{ formatGender(detailData && detailData.teamGenderType) || '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 팀 연령대</span>
              <span class="info-list-value">{{ formatAgeGroups(detailData && detailData.teamAgeGroups) || '-' }}</span>
            </div>
          </div>
          <p
            v-if="detailData && detailData.teamDescription"
            class="team-intro-text"
          >{{ detailData.teamDescription }}</p>
        </div>

        <!-- 매치 정보 (팀 정보는 위 칸에) -->
        <div class="section-block">
          <h3 class="section-title">매치 정보</h3>
          <div class="info-list">
            <div class="info-list-item">
              <span class="info-list-label">- 모집 성별</span>
              <span class="info-list-value">{{ genderText || '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 모집 연령대</span>
              <span class="info-list-value">{{ ageGroupsText || '-' }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">- 경기 시간</span>
              <span class="info-list-value">{{ durationText }}</span>
            </div>
          </div>
        </div>
      </template>

      <!-- =============== 참여자 명단 (리그: 팀별 구분) =============== -->
      <div
        v-if="detailType === 'league'"
        class="section-block"
      >
        <h3 class="section-title">참여자 명단</h3>
        <p v-if="detailData?.isTeamOwner && participants.length > 0" class="participant-hint">
          우리 팀 참여자를 누르면 연락처를 볼 수 있습니다 (팀 운영진 전용)
        </p>
        <div v-if="participants.length > 0">
          <!-- 홈팀 -->
          <div class="team-participant-group">
            <div class="team-participant-header">
              <img
                :src="homeTeamLogo | thumb"
                :alt="homeTeamName"
                class="team-participant-logo"
              >
              <span class="team-participant-team-name">{{ homeTeamName }}</span>
              <span class="team-participant-count">{{ homeParticipants.length }}명</span>
            </div>
            <div
              v-if="homeParticipants.length > 0"
              class="participant-grid"
            >
              <div
                v-for="p in homeParticipants"
                :key="p.uid || p.name"
                class="participant-item"
                :class="{ 'is-clickable': canViewContact(p) }"
                @click="openContact(p)"
              >
                <div
                  class="participant-avatar"
                  :style="p.profileImageUrl ? {} : { background: getAvatarColor(p.name) }"
                >
                  <img
                    v-if="p.profileImageUrl"
                    :src="p.profileImageUrl | thumb"
                    :alt="p.name"
                    class="participant-avatar-img"
                  />
                  <template v-else>{{ getInitial(p.name) }}</template>
                </div>
                <span class="participant-name">{{ p.name }}</span>
              </div>
            </div>
            <div
              v-else
              class="empty-participants"
            >
              <span>참여자가 없습니다.</span>
            </div>
          </div>

          <!-- 구분선 -->
          <div class="team-participant-divider"></div>

          <!-- 원정팀 -->
          <div class="team-participant-group">
            <div class="team-participant-header">
              <img
                :src="awayTeamLogo | thumb"
                :alt="awayTeamName"
                class="team-participant-logo"
              >
              <span class="team-participant-team-name">{{ awayTeamName }}</span>
              <span class="team-participant-count">{{ awayParticipants.length }}명</span>
            </div>
            <div
              v-if="awayParticipants.length > 0"
              class="participant-grid"
            >
              <div
                v-for="p in awayParticipants"
                :key="p.uid || p.name"
                class="participant-item"
                :class="{ 'is-clickable': canViewContact(p) }"
                @click="openContact(p)"
              >
                <div
                  class="participant-avatar"
                  :style="p.profileImageUrl ? {} : { background: getAvatarColor(p.name) }"
                >
                  <img
                    v-if="p.profileImageUrl"
                    :src="p.profileImageUrl | thumb"
                    :alt="p.name"
                    class="participant-avatar-img"
                  />
                  <template v-else>{{ getInitial(p.name) }}</template>
                </div>
                <span class="participant-name">{{ p.name }}</span>
              </div>
            </div>
            <div
              v-else
              class="empty-participants"
            >
              <span>참여자가 없습니다.</span>
            </div>
          </div>
        </div>
        <div
          v-else
          class="empty-participants"
        >
          <span>아직 참여자가 없습니다.</span>
        </div>
      </div>

      <!-- =============== 참여자 명단 (공통: 리그 제외) =============== -->
      <div
        v-else
        class="section-block"
      >
        <h3 class="section-title">참여자 명단</h3>
        <p v-if="detailData?.isTeamOwner && participants.length > 0" class="participant-hint">
          참여자를 누르면 연락처를 볼 수 있습니다 (팀 운영진 전용)
        </p>
        <!-- 팀원 / 게스트를 나눠 보여 준다(2026-12-15) -->
        <template v-if="participants.length > 0">
          <div
            v-for="group in participantGroups"
            :key="group.key"
            class="participant-group"
            :class="`participant-group--${group.key}`"
          >
            <div class="participant-group-header">
              <span
                class="participant-kind-badge"
                :class="`participant-kind-badge--${group.key}`"
              >{{ group.label }}</span>
              <span class="participant-group-count">{{ group.items.length }}명</span>
            </div>
            <div class="participant-grid">
              <div
                v-for="p in group.items"
                :key="p.uid || p.name"
                class="participant-item"
                :class="{ 'is-clickable': canViewContact(p), 'is-guest': group.key === 'guest' }"
                @click="openContact(p)"
              >
                <div
                  class="participant-avatar"
                  :style="p.profileImageUrl ? {} : { background: getAvatarColor(p.name) }"
                >
                  <img
                    v-if="p.profileImageUrl"
                    :src="p.profileImageUrl | thumb"
                    :alt="p.name"
                    class="participant-avatar-img"
                  />
                  <template v-else>{{ getInitial(p.name) }}</template>
                </div>
                <span class="participant-name">{{ p.name }}</span>
                <span
                  class="participant-kind-tag"
                  :class="`participant-kind-tag--${group.key}`"
                >{{ group.key === 'guest' ? '게스트' : '팀원' }}</span>
              </div>
            </div>
          </div>
        </template>
        <div
          v-else
          class="empty-participants"
        >
          <span>아직 참여자가 없습니다.</span>
        </div>
      </div>

      <!-- =============== 경기 스코어 · 입력 위임 (친선·자체 매치, 2026-12-15) =============== -->
      <div
        v-if="showScoreSection"
        class="section-block score-section"
      >
        <h3 class="section-title">경기 스코어</h3>
        <div class="score-section-row">
          <span class="score-section-label">현재 스코어</span>
          <b class="score-section-value">{{ homeScore !== null && awayScore !== null ? `${homeScore} : ${awayScore}` : '미입력' }}</b>
        </div>
        <div class="score-section-row">
          <span class="score-section-label">입력 담당</span>
          <b class="score-section-value">{{ detailData && detailData.scoreDelegateName ? `${detailData.scoreDelegateName} (위임)` : '팀 운영진' }}</b>
        </div>
        <div
          v-if="detailData && detailData.isTeamOwner"
          class="score-delegate-picker"
        >
          <el-select
            :value="detailData.scoreDelegateUid || ''"
            placeholder="스코어 입력을 맡길 참석자 선택"
            clearable
            :disabled="isAssigningDelegate || delegateCandidates.length === 0"
            @change="onDelegateChange"
          >
            <el-option
              v-for="p in delegateCandidates"
              :key="p.uid"
              :label="p.name"
              :value="p.uid"
            />
          </el-select>
          <p class="score-section-hint">
            {{ delegateCandidates.length === 0
              ? '참석자가 생기면 스코어 입력을 맡길 수 있습니다. (게스트 제외)'
              : '이 경기 참석자 한 명에게 스코어 입력을 맡깁니다. 게스트는 맡길 수 없습니다.' }}
          </p>
        </div>
        <el-button
          v-if="detailData && detailData.canEditScore && isMatchStarted"
          type="primary"
          class="score-section-btn"
          @click="openScoreModal"
        >
          {{ homeScore !== null && awayScore !== null ? '스코어 수정' : '스코어 입력' }}
        </el-button>
        <p
          v-else-if="detailData && detailData.canEditScore"
          class="score-section-hint"
        >
          경기가 시작된 뒤 스코어를 입력할 수 있습니다.
        </p>
      </div>

      <!-- 참여자 연락처 (팀 운영진 전용) -->
      <el-dialog
        :visible.sync="contactVisible"
        title="참여자 정보"
        width="320px"
        custom-class="contact-dialog"
        append-to-body
      >
        <div v-if="contactLoading" class="contact-loading"><i class="el-icon-loading"></i></div>
        <div v-else-if="contact" class="contact-body">
          <div class="contact-head">
            <div
              class="participant-avatar"
              :style="contact.profileImageUrl ? {} : { background: getAvatarColor(contact.name) }"
            >
              <img
                v-if="contact.profileImageUrl"
                :src="contact.profileImageUrl | thumb"
                :alt="contact.name"
                class="participant-avatar-img"
              />
              <template v-else>{{ getInitial(contact.name) }}</template>
            </div>
            <div>
              <div class="contact-name">{{ contact.name }}</div>
              <div v-if="contact.role" class="contact-role">{{ contact.role }}</div>
            </div>
          </div>
          <ul class="contact-list">
            <li><span>성별</span><b>{{ contact.gender === 0 ? '남자' : contact.gender === 1 ? '여자' : '-' }}</b></li>
            <li><span>나이</span><b>{{ contact.age ? `${contact.age}세` : '-' }}</b></li>
            <li><span>연령대</span><b>{{ contact.age ? `${Math.floor(contact.age / 10) * 10}대` : '-' }}</b></li>
            <li v-if="contact.position"><span>포지션</span><b>{{ contact.position }}</b></li>
            <li><span>연락처</span><b>{{ formatPhone(contact.phone) || '등록된 번호 없음' }}</b></li>
          </ul>
          <div v-if="contact.phone" class="contact-actions">
            <a class="contact-btn" :href="`tel:${contact.phone}`"><i class="el-icon-phone-outline"></i> 전화</a>
            <a class="contact-btn" :href="`sms:${contact.phone}`"><i class="el-icon-chat-dot-round"></i> 문자</a>
          </div>
          <p class="contact-notice">경기 진행 연락 목적으로만 사용해 주세요.</p>
        </div>
      </el-dialog>

      <!-- =============== Accordions (공통) =============== -->
      <!-- 모집 정보 (게스트만) -->
      <div
        v-if="detailType === 'guest'"
        class="accordion-section"
      >
        <div
          class="accordion-header"
          @click="toggleAccordion('recruitInfo')"
        >
          <span>모집 정보</span>
          <i
            class="el-icon-arrow-down accordion-arrow"
            :class="{ 'is-open': accordionOpen.recruitInfo }"
          ></i>
        </div>
        <div
          v-show="accordionOpen.recruitInfo"
          class="accordion-body"
        >
          <div class="info-list">
            <div class="info-list-item">
              <span class="info-list-label">모집 포지션</span>
              <span class="info-list-value">{{ positionLabel }}</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">참가비</span>
              <span class="info-list-value">{{ guestFeeDisplay }}</span>
            </div>
            <div
              v-if="guaranteedMinutes"
              class="info-list-item"
            >
              <span class="info-list-label">보장 시간</span>
              <span class="info-list-value">{{ guaranteedMinutes }}분</span>
            </div>
            <div class="info-list-item">
              <span class="info-list-label">모집 인원</span>
              <span class="info-list-value">{{ currentMembers }} / {{ maxMembers }}명</span>
            </div>
          </div>
        </div>
      </div>

      <!-- 구장 정보 -->
      <div class="accordion-section">
        <div
          class="accordion-header"
          @click="toggleAccordion('stadium')"
        >
          <span>구장 정보</span>
          <i
            class="el-icon-arrow-down accordion-arrow"
            :class="{ 'is-open': accordionOpen.stadium }"
          ></i>
        </div>
        <div
          v-show="accordionOpen.stadium"
          class="accordion-body"
        >
          <div class="info-list">
            <div class="info-list-item">
              <span class="info-list-label">구장명</span>
              <span class="info-list-value">{{ stadiumName }}</span>
            </div>
            <!-- <div
              v-if="stadiumAddress"
              class="info-list-item"
            >
              <span class="info-list-label">주소</span>
              <span class="info-list-value">{{ stadiumAddress }}</span>
            </div> -->
          </div>
        </div>
      </div>

      <!-- 리그 규칙 (리그만) / 매치 규칙 (나머지) -->
      <div
        v-if="detailType === 'league' && leagueRules"
        class="accordion-section"
      >
        <div
          class="accordion-header"
          @click="toggleAccordion('rules')"
        >
          <span>리그 규칙</span>
          <i
            class="el-icon-arrow-down accordion-arrow"
            :class="{ 'is-open': accordionOpen.rules }"
          ></i>
        </div>
        <div
          v-show="accordionOpen.rules"
          class="accordion-body"
        >
          <!-- 관리자 리그 규칙은 일반 텍스트(textarea) — v-html이면 '<' 등이 태그로 해석됐다(2026-12-04) -->
          <div class="accordion-text">{{ leagueRules }}</div>
        </div>
      </div>
      <div
        v-if="detailType !== 'league'"
        class="accordion-section"
      >
        <div
          class="accordion-header"
          @click="toggleAccordion('rules')"
        >
          <span>매치 규칙</span>
          <i
            class="el-icon-arrow-down accordion-arrow"
            :class="{ 'is-open': accordionOpen.rules }"
          ></i>
        </div>
        <div
          v-show="accordionOpen.rules"
          class="accordion-body"
        >
          <p class="accordion-text">{{ detailData?.matchRules || '별도의 특별한 규칙은 없습니다.' }}</p>
        </div>
      </div>

      <!-- 추가 사항 (리그 제외) -->
      <div
        v-if="detailType !== 'league' && additionalInfo"
        class="accordion-section"
      >
        <div
          class="accordion-header"
          @click="toggleAccordion('additional')"
        >
          <span>추가 사항</span>
          <i
            class="el-icon-arrow-down accordion-arrow"
            :class="{ 'is-open': accordionOpen.additional }"
          ></i>
        </div>
        <div
          v-show="accordionOpen.additional"
          class="accordion-body"
        >
          <p class="accordion-text">{{ additionalInfo }}</p>
        </div>
      </div>

      <!-- Apply Button (Fixed Bottom) -->
      <div class="apply-button-wrapper">
        <el-button
          v-if="showCompleteButton"
          type="primary"
          class="apply-button apply-button--complete"
          @click="openCompleteModal"
        >
          경기종료
        </el-button>
        <el-button
          v-else-if="showMannerButton"
          type="primary"
          class="apply-button apply-button--manner"
          @click="openMannerForParticipant"
        >
          매너점수 입력
        </el-button>
        <el-button
          v-else-if="isGameEnded"
          class="apply-button apply-button--closed"
          disabled
        >
          경기 종료
        </el-button>
        <div
          v-else-if="canCancelGuest"
          class="apply-button-row"
        >
          <el-button
            class="apply-button apply-button--applied"
            disabled
          >
            신청 완료
          </el-button>
          <el-button
            class="apply-button apply-button--cancel"
            :loading="isCancellingGuest"
            @click="handleCancelGuest"
          >
            신청 취소
          </el-button>
        </div>
        <el-button
          v-else-if="alreadyApplied && !detailData?.hasRatedManner && !isGameEnded"
          class="apply-button apply-button--applied"
          disabled
        >
          신청 완료
        </el-button>
        <el-button
          v-else-if="canApply"
          type="primary"
          class="apply-button"
          :loading="isApplying"
          :disabled="isRecruitmentClosed"
          @click="handleApply"
        >
          {{ applyButtonText }}
        </el-button>
        <el-button
          v-else-if="isRecruitmentClosed && !isGameEnded"
          class="apply-button apply-button--closed"
          disabled
        >
          모집 완료
        </el-button>
        <el-button
          v-else
          class="apply-button apply-button--closed"
          disabled
        >
          신청 불가
        </el-button>
      </div>

      <!-- 리그 경기 결과 입력 모달 (관리자 전용) -->
      <el-dialog
        :visible.sync="showLeagueResultModal"
        :close-on-click-modal="false"
        :show-close="true"
        custom-class="match-result-dialog"
        width="90%"
        top="10vh"
      >
        <div class="result-modal">
          <div class="result-modal-title">{{ resultModalMode === 'score' ? '스코어를 입력해 주세요!' : '경기 결과를 입력해 주세요!' }}</div>
          <div class="result-modal-versus">
            <div class="result-team">
              <img :src="homeTeamLogo | thumb" :alt="homeTeamName" class="result-team-logo">
              <span class="result-team-name">{{ homeTeamName }}</span>
            </div>
            <div class="result-vs">VS</div>
            <div class="result-team">
              <img :src="awayTeamLogo | thumb" :alt="awayTeamName" class="result-team-logo">
              <span class="result-team-name">{{ awayTeamName }}</span>
            </div>
          </div>
          <div class="result-score-input">
            <div class="score-control">
              <el-button
                icon="el-icon-minus"
                circle
                size="small"
                :disabled="leagueInputHomeScore <= 0"
                @click="leagueInputHomeScore = Math.max(0, leagueInputHomeScore - 1)"
              />
              <span class="score-value">{{ leagueInputHomeScore }}</span>
              <el-button
                icon="el-icon-plus"
                circle
                size="small"
                @click="leagueInputHomeScore += 1"
              />
            </div>
            <div class="score-divider">-</div>
            <div class="score-control">
              <el-button
                icon="el-icon-minus"
                circle
                size="small"
                :disabled="leagueInputAwayScore <= 0"
                @click="leagueInputAwayScore = Math.max(0, leagueInputAwayScore - 1)"
              />
              <span class="score-value">{{ leagueInputAwayScore }}</span>
              <el-button
                icon="el-icon-plus"
                circle
                size="small"
                @click="leagueInputAwayScore += 1"
              />
            </div>
          </div>
          <el-button
            type="primary"
            class="result-submit-btn"
            :loading="isSubmittingLeagueResult"
            @click="handleLeagueResult"
          >
            저장하기
          </el-button>
        </div>
      </el-dialog>

      <!-- 팀 관리자 점수 제출 모달 -->
      <el-dialog
        :visible.sync="showManagerScoreModal"
        :close-on-click-modal="false"
        :show-close="true"
        custom-class="match-result-dialog"
        width="90%"
        top="10vh"
      >
        <div class="result-modal">
          <div class="result-modal-title">점수를 입력해 주세요!</div>
          <div class="result-modal-versus">
            <div class="result-team">
              <img :src="homeTeamLogo | thumb" :alt="homeTeamName" class="result-team-logo">
              <span class="result-team-name">{{ homeTeamName }}</span>
            </div>
            <div class="result-vs">VS</div>
            <div class="result-team">
              <img :src="awayTeamLogo | thumb" :alt="awayTeamName" class="result-team-logo">
              <span class="result-team-name">{{ awayTeamName }}</span>
            </div>
          </div>
          <div class="result-score-input">
            <div class="score-control">
              <el-button
                icon="el-icon-minus"
                circle
                size="small"
                :disabled="managerInputHomeScore <= 0"
                @click="managerInputHomeScore = Math.max(0, managerInputHomeScore - 1)"
              />
              <span class="score-value">{{ managerInputHomeScore }}</span>
              <el-button
                icon="el-icon-plus"
                circle
                size="small"
                @click="managerInputHomeScore += 1"
              />
            </div>
            <div class="score-divider">-</div>
            <div class="score-control">
              <el-button
                icon="el-icon-minus"
                circle
                size="small"
                :disabled="managerInputAwayScore <= 0"
                @click="managerInputAwayScore = Math.max(0, managerInputAwayScore - 1)"
              />
              <span class="score-value">{{ managerInputAwayScore }}</span>
              <el-button
                icon="el-icon-plus"
                circle
                size="small"
                @click="managerInputAwayScore += 1"
              />
            </div>
          </div>
          <p
            v-if="detailData && detailData.myTeamSubmitted"
            class="manager-score-notice"
          >
            이미 제출한 점수가 있습니다. 수정하면 양측 점수를 다시 비교합니다.
          </p>
          <el-button
            type="primary"
            class="result-submit-btn"
            :loading="isSubmittingManagerScore"
            @click="handleManagerScoreSubmit"
          >
            제출하기
          </el-button>
        </div>
      </el-dialog>

      <!-- 경기 결과 입력 모달 -->
      <el-dialog
        :visible.sync="showResultModal"
        :close-on-click-modal="false"
        :show-close="true"
        custom-class="match-result-dialog"
        width="90%"
        top="10vh"
      >
        <div class="result-modal">
          <div class="result-modal-title">경기 결과를 입력해 주세요!</div>
          <div class="result-modal-date">{{ formattedDateTime }}</div>
          <div class="result-modal-stadium">{{ stadiumName }}</div>
          <div class="result-modal-team-single">
            <img :src="hostTeamLogo | thumb" :alt="hostTeamName" class="result-team-logo">
            <span class="result-team-name">{{ hostTeamName }}</span>
          </div>
          <div class="result-score-input">
            <div class="score-control">
              <el-button
                icon="el-icon-minus"
                circle
                size="small"
                :disabled="inputHomeScore <= 0"
                @click="inputHomeScore = Math.max(0, inputHomeScore - 1)"
              ></el-button>
              <span class="score-value">{{ inputHomeScore }}</span>
              <el-button
                icon="el-icon-plus"
                circle
                size="small"
                @click="inputHomeScore += 1"
              ></el-button>
            </div>
            <div class="score-divider">-</div>
            <div class="score-control">
              <el-button
                icon="el-icon-minus"
                circle
                size="small"
                :disabled="inputAwayScore <= 0"
                @click="inputAwayScore = Math.max(0, inputAwayScore - 1)"
              ></el-button>
              <span class="score-value">{{ inputAwayScore }}</span>
              <el-button
                icon="el-icon-plus"
                circle
                size="small"
                @click="inputAwayScore += 1"
              ></el-button>
            </div>
          </div>
          <el-button
            type="primary"
            class="result-submit-btn"
            :loading="isSubmittingResult"
            @click="resultModalMode === 'score' ? submitScoreOnly() : submitMatchResult()"
          >
            {{ resultModalMode === 'score' ? '스코어 저장' : '경기결과 입력하기' }}
          </el-button>
        </div>
      </el-dialog>

      <!-- 매너 점수 평가 모달 -->
      <el-dialog
        :visible.sync="showMannerModal"
        :close-on-click-modal="false"
        :show-close="true"
        custom-class="manner-rating-dialog"
        width="90%"
        top="10vh"
      >
        <div class="manner-modal">
          <div class="manner-modal-title">상대팀의 매너 점수를 기록해 주세요!</div>
          <div class="manner-modal-desc">
            {{ mannerModalDescription }}
          </div>
          <div class="manner-modal-team">
            <img :src="mannerRatedTeamLogo | thumb" :alt="mannerRatedTeamName" class="manner-team-logo">
            <span class="manner-team-name">{{ mannerRatedTeamName }}</span>
          </div>
          <div class="manner-stars">
            <i
              v-for="star in 5"
              :key="star"
              class="manner-star"
              :class="{ 'active': star <= mannerScore, 'el-icon-star-on': star <= mannerScore, 'el-icon-star-off': star > mannerScore }"
              @click="mannerScore = star"
            ></i>
          </div>
          <div class="manner-score-text">{{ mannerScore }}점</div>
          <el-button
            type="primary"
            class="manner-submit-btn"
            :loading="isSubmittingManner"
            :disabled="mannerScore === 0"
            @click="submitMannerRating"
          >
            매너 점수 기록하기
          </el-button>
        </div>
      </el-dialog>
    </div>
  </div>
</template>

<script lang="ts">
import {
  Vue, Component,
} from 'vue-property-decorator';
import {
  getMatchDetail, applyToMatch, completeMatch, rateTeamManner, getMatchConfig,
  assignScoreDelegate, updateMatchScore,
} from '@/api/match';
import { getGuestRecruitmentDetail, applyAsGuest, cancelMyGuestApplication } from '@/api/guest';
import { getParticipantContact, ParticipantContact, ParticipantContextType } from '@/api/participant';
import {
  getLeagueDetail, getLeagueMatchDetail, updateMatchResult, applyToLeagueMatch,
  submitLeagueMatchScore,
} from '@/api/league';
import { UserModule } from '@/store/modules/user';
import { isMatchEnded } from '@/utils/matchTime';
import { getWallet } from '@/api/cash';
import { getMyTeams } from '@/api/team';
import { ElButton } from 'element-ui/types/button';
import { fileUrl, THUMB } from '@/utils/fileUrl';

type DetailType = 'league' | 'friendly' | 'free' | 'guest'

interface AccordionState {
  stadium: boolean
  rules: boolean
  recruitInfo: boolean
  additional: boolean
}

@Component
export default class MatchDetail extends Vue {
  private isLoading = true

  private isCancellingGuest = false;

  private contactVisible = false;

  private contactLoading = false;

  private contact: ParticipantContact | null = null;

  /** 신청 확인창에 붙이는 연락처 제공 안내 (가입 시 받은 제3자 제공 동의의 고지) */
  private readonly contactNotice = '\n\n※ 신청하면 경기 진행 연락을 위해 운영 팀(팀 운영자)에게 이름·연락처·성별·나이가 제공됩니다.';

  /** 신청 취소 기한(경기 N일 전) — 서버 MatchConfig.cancelDaysBeforeMatch */
  private cancelDaysBeforeMatch = 1;

  private isApplying = false

  private showResultModal = false

  /** 결과 입력창 용도 — complete: 경기종료+결과(운영진), score: 스코어만 저장(운영진·위임받은 참석자) */
  private resultModalMode: 'complete' | 'score' = 'complete'

  private isAssigningDelegate = false

  private showMannerModal = false

  private inputHomeScore = 0

  private inputAwayScore = 0

  private isSubmittingResult = false

  private isSubmittingManner = false

  private mannerScore = 0

  private mannerRatedTeamUid = ''

  private mannerRatedTeamName = ''

  private mannerRatedTeamLogo = ''

  private error: string | null = null

  private showLeagueResultModal = false

  private leagueInputHomeScore = 0

  private leagueInputAwayScore = 0

  private isSubmittingLeagueResult = false

  private showManagerScoreModal = false

  private managerInputHomeScore = 0

  private managerInputAwayScore = 0

  private isSubmittingManagerScore = false

  private detailType: DetailType = 'friendly'

  private detailData: any = null

  private leagueData: any = null

  private accordionOpen: AccordionState = {
    stadium: false,
    rules: false,
    recruitInfo: false,
    additional: false,
  }

  private avatarColors = [
    '#061da1', '#e74c3c', '#27ae60', '#f39c12',
    '#8e44ad', '#16a085', '#d35400', '#2c3e50',
  ]

  // ==================== Computed Properties ====================

  get matchUid(): string {
    return this.$route.params.uid || '';
  }

  get isAdmin(): boolean {
    return UserModule.roles?.includes('ROLE_ADMIN') ?? false;
  }

  get routeType(): string {
    return (this.$route.query.type as string) || 'match';
  }

  get stadiumImage(): string {
    return 'https://images.unsplash.com/photo-1575361204480-aadea25e6e68?w=800&h=400&fit=crop';
  }

  get matchTypeBadge(): string {
    switch (this.detailType) {
      case 'league': return '리그 매치';
      case 'friendly': return '친선 경기';
      case 'free': return '자유 경기';
      case 'guest': return '게스트 모집';
      default: return '';
    }
  }

  get matchFormatBadge(): string {
    const format = this.detailData?.matchFormat;
    if (!format) return '';
    const formatMap: { [key: string]: string } = {
      FOUR_VS_FOUR: '4 vs 4',
      FIVE_VS_FIVE: '5 vs 5',
      SIX_VS_SIX: '6 vs 6',
      SEVEN_VS_SEVEN: '7 vs 7',
    };
    return formatMap[format] || format;
  }

  get matchFormat(): string {
    return this.detailData?.matchFormat || '';
  }

  /**
   * 경기가 끝났는가. 게스트 모집의 COMPLETED는 "정원 마감"일 뿐이라(경기 종료 아님) 경기 시간으로 판단한다(2026-12-09).
   * 일반 매치도 운영진이 종료를 누르기 전이라도 경기 끝 시각(시작 + 소요 시간)이 지나면 종료로 보인다(2026-12-11).
   * 서버 상태는 그대로 — 정산은 운영진이 종료한 매치만 대상이다.
   */
  get isGameEnded(): boolean {
    const status = this.detailData?.status;
    if (status === 'CANCELLED') return false;
    if (this.detailType === 'guest') return this.isMatchTimeOver;
    if (status === 'COMPLETED') return true;
    return this.detailType !== 'league' && this.isMatchTimeOver;
  }

  /** 경기 끝 시각(시작 + 소요 시간)이 지났는가 */
  /** 경기 시작 시각이 지났는가 — 스코어 입력은 시작 후에만(서버도 같은 기준) */
  get isMatchStarted(): boolean {
    const d = this.detailData;
    if (!d?.matchDate) return false;
    const [y, m, day] = String(d.matchDate).slice(0, 10).split('-').map(Number);
    const [hh, mm] = String(d.matchTime || '00:00').split(':').map(Number);
    return new Date(y, m - 1, day, hh || 0, mm || 0).getTime() <= Date.now();
  }

  /** 친선·자체 매치의 스코어 칸 — 취소된 경기는 숨김 */
  get showScoreSection(): boolean {
    if (this.detailType !== 'friendly' && this.detailType !== 'free') return false;
    const d = this.detailData;
    if (!d || d.status === 'CANCELLED') return false;
    return d.isTeamOwner === true || d.canEditScore === true || (this.homeScore !== null && this.awayScore !== null);
  }

  /** 스코어 입력을 맡길 수 있는 사람 — 이 경기 참석자 중 게스트가 아닌 사람 */
  get delegateCandidates(): any[] {
    return (this.detailData?.participants || []).filter((p: any) => p.uid && p.guest !== true);
  }

  get isMatchTimeOver(): boolean {
    const d = this.detailData;
    return isMatchEnded(d?.matchDate, d?.matchTime, d?.durationHours);
  }

  get statusBadge(): string {
    const status = this.detailData?.status;
    if (!status) return '';
    if (status !== 'CANCELLED' && this.isGameEnded) return '경기종료';
    if (this.detailType === 'guest' && status === 'COMPLETED') return '모집완료';
    const statusMap: { [key: string]: string } = {
      RECRUITING: '모집중',
      MATCHED: '매칭완료',
      COMPLETED: '경기종료',
      CANCELLED: '취소됨',
      SCHEDULED: '예정',
      IN_PROGRESS: '진행중',
      EXPIRED: '만료',
    };
    return statusMap[status] || '';
  }

  get statusBadgeClass(): string {
    const status = this.detailData?.status;
    if (!status) return '';
    if (this.isGameEnded) return 'status--inactive';
    if (status === 'RECRUITING' || status === 'SCHEDULED') return 'status--active';
    if (status === 'COMPLETED' || status === 'EXPIRED' || status === 'CANCELLED') return 'status--inactive';
    return 'status--progress';
  }

  get formattedDateTime(): string {
    const date = this.detailData?.matchDate;
    if (!date) return '';
    const d = new Date(date);
    const days = ['일', '월', '화', '수', '목', '금', '토'];
    const year = String(d.getFullYear()).padStart(2, '0');
    const month = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    const dayName = days[d.getDay()];
    let result = `${year}년 ${month}월 ${day}일 (${dayName}요일)`;
    const time = this.detailData?.matchTime;
    if (time) {
      const t = typeof time === 'string' && time.includes(':') ? time.substring(0, 5) : String(time);
      result += ` ${t}`;
    }
    return result;
  }

  get stadiumName(): string {
    return this.detailData?.stadiumName || '정보 없음';
  }

  get stadiumAddress(): string {
    return this.detailData?.stadiumAddress || '';
  }

  get displayFee(): number | null {
    const fee = this.detailData?.fee;
    if (fee === undefined || fee === null) return null;
    return fee;
  }

  get feeLabel(): string {
    if (this.detailType === 'guest') return '게스트 당';
    if (this.detailType === 'free') return '개인 당';
    return '팀 당';
  }

  // League match fields
  get homeTeamName(): string {
    return this.detailData?.homeTeamName || '';
  }

  get homeTeamLogo(): string {
    const url = this.detailData?.homeTeamLogoUrl;
    if (url) {
      return fileUrl(url, THUMB.SMALL);
    }
    return this.generateAvatar(this.homeTeamName);
  }

  get awayTeamName(): string {
    return this.detailData?.awayTeamName || '';
  }

  get awayTeamLogo(): string {
    const url = this.detailData?.awayTeamLogoUrl;
    if (url) {
      return fileUrl(url, THUMB.SMALL);
    }
    return this.generateAvatar(this.awayTeamName);
  }

  get homeScore(): number | null {
    const score = this.detailData?.homeScore;
    return score !== undefined && score !== null ? score : null;
  }

  get awayScore(): number | null {
    const score = this.detailData?.awayScore;
    return score !== undefined && score !== null ? score : null;
  }

  get leagueRules(): string {
    return this.leagueData?.rules || '';
  }

  // Friendly/Free match fields
  get hostTeamName(): string {
    return this.detailData?.hostTeamName
      || this.detailData?.teamName
      || '';
  }

  get hostTeamLogo(): string {
    const url = this.detailData?.hostTeamLogoUrl || this.detailData?.teamLogoUrl;
    if (url) {
      return fileUrl(url, THUMB.SMALL);
    }
    return this.generateAvatar(this.hostTeamName);
  }

  get opponentTeamName(): string {
    return this.detailData?.guestTeamName
      || this.detailData?.opponentTeamName
      || '';
  }

  get opponentTeamLogo(): string {
    const url = this.detailData?.guestTeamLogoUrl || this.detailData?.opponentTeamLogoUrl;
    if (url) {
      return fileUrl(url, THUMB.SMALL);
    }
    return this.generateAvatar(this.opponentTeamName);
  }

  get hostMannerScore(): number {
    return this.detailData?.hostTeamMannerScore
      || this.detailData?.teamMannerScore
      || 0;
  }

  get additionalInfo(): string {
    return this.detailData?.additionalInfo || this.detailData?.description || '';
  }

  // Guest fields
  get positionLabel(): string {
    const pos = this.detailData?.positionType;
    if (!pos) return '전체';
    const posMap: { [key: string]: string } = {
      FIELD: '필드',
      GK: '골키퍼',
      ANY: '전체',
    };
    return posMap[pos] || pos;
  }

  get guestFeeDisplay(): string {
    const fee = this.detailData?.fee;
    if (fee === undefined || fee === null || fee === 0) return '무료';
    return `${fee.toLocaleString()}원`;
  }

  get guaranteedMinutes(): number | null {
    return this.detailData?.guaranteedMinutes || null;
  }

  get currentMembers(): number {
    if (this.detailType === 'guest') {
      return this.detailData?.currentGuests || 0;
    }
    return this.detailData?.currentPlayers || 0;
  }

  get maxMembers(): number {
    if (this.detailType === 'guest') {
      return this.detailData?.maxGuests || 0;
    }
    return this.detailData?.maxPlayers || 0;
  }

  get recruitmentPercent(): number {
    if (this.maxMembers === 0) return 0;
    return Math.min((this.currentMembers / this.maxMembers) * 100, 100);
  }

  get isRecruitmentClosed(): boolean {
    const status = this.detailData?.status;
    if (status === 'COMPLETED' || status === 'CANCELLED' || status === 'EXPIRED' || status === 'MATCHED') {
      return true;
    }
    if (this.detailType === 'guest' || this.detailType === 'free' || this.detailType === 'friendly') {
      return this.maxMembers > 0 && this.currentMembers >= this.maxMembers;
    }
    return false;
  }

  get alreadyApplied(): boolean {
    return this.detailData?.alreadyApplied === true;
  }

  /**
   * 게스트 신청 취소 가능 — 서버와 같은 날짜 단위 비교: 경기일 > (오늘 + N일)
   */
  get canCancelGuest(): boolean {
    if (this.detailType !== 'guest' || !this.alreadyApplied) return false;
    const status = this.detailData?.status;
    if (status !== 'RECRUITING' && status !== 'COMPLETED') return false;
    const matchDate = String(this.detailData?.matchDate || '').slice(0, 10);
    if (!matchDate) return false;
    const d = new Date();
    d.setDate(d.getDate() + this.cancelDaysBeforeMatch);
    const deadline = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
    return matchDate > deadline;
  }

  get canApply(): boolean {
    if (this.alreadyApplied) return false;
    if (this.isMatchDatePassed) return false;
    if (this.detailType === 'league') {
      return this.detailData?.status === 'SCHEDULED';
    }
    return true;
  }

  get applyButtonText(): string {
    if (this.isRecruitmentClosed) return '모집 완료';
    if (this.detailType === 'league') return '리그 경기 참가 신청하기';
    const fee = this.detailData?.fee || 0;
    const feeText = fee > 0 ? ` (${fee.toLocaleString()}원)` : '';
    if (this.detailType === 'guest') return `게스트 신청하기${feeText}`;
    if (this.detailType === 'friendly') return `매치 신청하기${feeText}`;
    if (this.detailType === 'free') return `참가 신청하기${feeText}`;
    return '신청하기';
  }

  /* eslint-disable no-bitwise */
  get genderText(): string {
    return this.formatGender(this.detailData?.genderType);
  }

  get ageGroupsText(): string {
    return this.formatAgeGroups(this.detailData?.ageGroups);
  }

  /** 성별 코드(0 남·1 여·2 무관) → 글자 */
  private formatGender(val?: number | null): string {
    if (val === 0) return '남자';
    if (val === 1) return '여자';
    if (val === 2) return '남녀무관';
    return '';
  }

  /** 연령대 비트마스크(10대=1 … 50대 이상=16, 0·31=무관) → 글자 */
  private formatAgeGroups(val?: number | null): string {
    if (val == null) return '';
    if (val === 0 || val === 31) return '나이 무관';
    const labels = ['10대', '20대', '30대', '40대', '50대 이상'];
    const ages: string[] = [];
    labels.forEach((label, i) => {
      if (val & (1 << i)) ages.push(label);
    });
    return ages.join(', ');
  }
  /* eslint-enable no-bitwise */

  get durationText(): string {
    const hours = this.detailData?.durationHours;
    if (!hours) return '-';
    return `${hours}시간`;
  }

  get leagueRecord(): string {
    const d = this.detailData;
    if (!d) return '-';
    const wins = d.totalWins || 0;
    const draws = d.totalDraws || 0;
    const losses = d.totalLosses || 0;
    return `${wins}승 ${draws}무 ${losses}패`;
  }

  get leagueStandingRecord(): string {
    if (!this.leagueData?.standings?.length) return '-';
    const home = this.leagueData.standings.find((s: any) => s.teamUid === this.detailData?.homeTeamUid);
    if (!home) return '-';
    return `${home.wins || 0}승 ${home.draws || 0}무 ${home.losses || 0}패`;
  }

  get homeTeamTotalRecord(): string {
    const d = this.detailData;
    if (!d) return '-';
    return `${d.homeTeamTotalWins || 0}승 ${d.homeTeamTotalDraws || 0}무 ${d.homeTeamTotalLosses || 0}패`;
  }

  get awayTeamTotalRecord(): string {
    const d = this.detailData;
    if (!d) return '-';
    return `${d.awayTeamTotalWins || 0}승 ${d.awayTeamTotalDraws || 0}무 ${d.awayTeamTotalLosses || 0}패`;
  }

  get homeTeamLeagueRecord(): string {
    const s = this.leagueData?.standings?.find((st: any) => st.teamUid === this.detailData?.homeTeamUid);
    if (!s) return '-';
    return `${s.wins || 0}승 ${s.draws || 0}무 ${s.losses || 0}패`;
  }

  get awayTeamLeagueRecord(): string {
    const s = this.leagueData?.standings?.find((st: any) => st.teamUid === this.detailData?.awayTeamUid);
    if (!s) return '-';
    return `${s.wins || 0}승 ${s.draws || 0}무 ${s.losses || 0}패`;
  }

  get leagueRankingText(): string {
    const ranking = this.detailData?.leagueRanking;
    if (!ranking) return '-';
    return `${ranking}위`;
  }

  /** 팀 운영진만, 리그는 우리 팀 참여자만 연락처를 볼 수 있다(서버도 같은 규칙으로 검사) */
  private canViewContact(p: any): boolean {
    if (!this.detailData?.isTeamOwner || !p?.uid) return false;
    if (this.detailType === 'league') {
      const myTeam = this.detailData?.myTeamUid;
      return !myTeam || p.teamUid === myTeam;
    }
    return true;
  }

  private async openContact(p: any): Promise<void> {
    if (!this.canViewContact(p)) return;
    const typeMap: Record<string, ParticipantContextType> = {
      guest: 'GUEST', friendly: 'MATCH', free: 'MATCH', league: 'LEAGUE',
    };
    const type = typeMap[this.detailType];
    if (!type) return;
    this.contact = null;
    this.contactLoading = true;
    this.contactVisible = true;
    try {
      const res = await getParticipantContact(type, this.matchUid, p.uid);
      this.contact = res.data;
    } catch (e: any) {
      this.contactVisible = false;
      this.$message.error(e?.response?.data?.message || '참여자 정보를 불러오지 못했습니다.');
    } finally {
      this.contactLoading = false;
    }
  }

  private formatPhone(phone?: string): string {
    if (!phone) return '';
    const d = phone.replace(/\D/g, '');
    if (d.length === 11) return `${d.slice(0, 3)}-${d.slice(3, 7)}-${d.slice(7)}`;
    if (d.length === 10) return `${d.slice(0, 3)}-${d.slice(3, 6)}-${d.slice(6)}`;
    return phone;
  }

  /** 참여자 = 게스트 여부로 나눈 묶음. 서버가 guest 값을 주지 않으면 팀 이름 '게스트'로 판단 */
  get participantGroups(): { key: 'member' | 'guest', label: string, items: any[] }[] {
    const isGuest = (p: any) => (p.guest !== undefined && p.guest !== null ? p.guest === true : p.teamName === '게스트');
    const members = this.participants.filter((p) => !isGuest(p));
    const guests = this.participants.filter((p) => isGuest(p));
    const groups: { key: 'member' | 'guest', label: string, items: any[] }[] = [];
    if (members.length) groups.push({ key: 'member', label: this.hostTeamName ? `${this.hostTeamName} 팀원` : '팀원', items: members });
    if (guests.length) groups.push({ key: 'guest', label: '게스트', items: guests });
    return groups;
  }

  get participants(): any[] {
    const d = this.detailData;
    if (!d) return [];
    if (d.participants && Array.isArray(d.participants)) return d.participants;
    if (d.guests && Array.isArray(d.guests)) return d.guests;
    if (d.members && Array.isArray(d.members)) return d.members;
    return [];
  }

  get homeParticipants(): any[] {
    const homeTeamUid = this.detailData?.homeTeamUid;
    if (!homeTeamUid) return this.participants;
    return this.participants.filter((p) => p.teamUid === homeTeamUid);
  }

  get awayParticipants(): any[] {
    const awayTeamUid = this.detailData?.awayTeamUid;
    if (!awayTeamUid) return [];
    return this.participants.filter((p) => p.teamUid === awayTeamUid);
  }

  /**
   * 경기 종료 후 팀 관리자(OWNER/MANAGER)에게 점수 제출 버튼 표시
   */
  get showManagerScoreInput(): boolean {
    if (this.detailType !== 'league') return false;
    const status = this.detailData?.status;
    if (status === 'COMPLETED' || status === 'CANCELLED') return false;
    return this.detailData?.isTeamOwner === true && this.isMatchDatePassed;
  }

  /**
   * 경기 끝 시각이 지났고, 현재 사용자가 팀 운영진(또는 스코어 입력을 위임받은 참석자)이며, 아직 종료하지 않은 경우 경기종료 버튼 표시.
   * 게스트 모집 화면에서도 연결된 매치를 종료할 수 있다(2026-12-11) — 예전엔 게스트 모집 화면에 버튼이 없어
   * 운영진이 매치 화면을 따로 찾아 들어가야 했다.
   */
  get showCompleteButton(): boolean {
    if (this.detailType === 'league') return false;
    // 운영진 또는 스코어 입력을 위임받은 참석자(canEditScore, 2026-12-15)
    const canEnd = this.detailData?.isTeamOwner === true
      || (this.detailType !== 'guest' && this.detailData?.canEditScore === true);
    if (!canEnd || !this.isMatchTimeOver) return false;
    if (this.detailType === 'guest') {
      if (!this.detailData?.matchUid || !this.detailData?.matchStatus) return false;
      const matchStatus = this.detailData.matchStatus;
      return matchStatus !== 'COMPLETED' && matchStatus !== 'CANCELLED' && this.detailData?.status !== 'CANCELLED';
    }
    const status = this.detailData?.status;
    return status !== 'COMPLETED' && status !== 'CANCELLED';
  }

  /** 종료할 매치 — 게스트 모집 화면이면 연결된 매치 */
  get completeTargetMatchUid(): string {
    if (this.detailType === 'guest') return this.detailData?.matchUid || '';
    return this.matchUid;
  }

  get isMatchDatePassed(): boolean {
    const date = this.detailData?.matchDate;
    if (!date) return false;
    const matchDate = new Date(date);
    const now = new Date();
    const time = this.detailData?.matchTime;
    if (time && typeof time === 'string' && time.includes(':')) {
      const [hours, minutes] = time.split(':').map(Number);
      matchDate.setHours(hours, minutes, 0, 0);
      // 경기 시간이 지났으면 true
      return matchDate < now;
    }
    // 시간 정보가 없으면 날짜만 비교 (당일 포함)
    matchDate.setHours(23, 59, 59, 999);
    return matchDate < now;
  }

  /**
   * 경기 완료 후 참여자가 매너점수를 입력할 수 있는 버튼 표시
   */
  get showMannerButton(): boolean {
    if (this.detailType !== 'league') return false;
    const status = this.detailData?.status;
    if (status !== 'COMPLETED') return false;
    if (this.detailData?.hasRatedManner) return false;
    return this.alreadyApplied;
  }

  get opponentTeamUid(): string {
    return this.detailData?.guestTeamUid || '';
  }

  get mannerModalDescription(): string {
    const date = this.detailData?.matchDate;
    if (!date) return '';
    const d = new Date(date);
    const days = ['일', '월', '화', '수', '목', '금', '토'];
    const month = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    const dayName = days[d.getDay()];
    const time = this.detailData?.matchTime || '';
    const timeStr = typeof time === 'string' && time.includes(':') ? time.substring(0, 5) : String(time);
    const stadium = this.stadiumName;
    const teamName = this.mannerRatedTeamName || '상대팀';
    return `${month}월 ${day}일 (${dayName}) ${timeStr} ${stadium}에서 진행한 ${teamName}의 매너 점수를 기록해주세요.`;
  }

  // ==================== Lifecycle ====================

  async created(): Promise<void> {
    await this.loadDetail();
  }

  private goBack(): void {
    this.$router.go(-1);
  }

  // ==================== Methods ====================

  private generateAvatar(name: string): string {
    const initials = (name || '?').substring(0, 2);
    return `https://ui-avatars.com/api/?name=${encodeURIComponent(initials)}&background=061da1&color=fff&size=80`;
  }

  private handleImageError(event: Event): void {
    const img = event.target as HTMLImageElement;
    img.src = 'https://images.unsplash.com/photo-1575361204480-aadea25e6e68?w=800&h=400&fit=crop';
  }

  private toggleAccordion(key: keyof AccordionState): void {
    this.accordionOpen[key] = !this.accordionOpen[key];
  }

  private getInitial(name: string): string {
    return (name || '?').substring(0, 1);
  }

  private getAvatarColor(name: string): string {
    let hash = 0;
    for (let i = 0; i < (name || '').length; i += 1) {
      hash = name.charCodeAt(i) + ((hash << 5) - hash); // eslint-disable-line no-bitwise
    }
    return this.avatarColors[Math.abs(hash) % this.avatarColors.length];
  }

  private async loadDetail(): Promise<void> {
    this.isLoading = true;
    this.error = null;

    try {
      const type = this.routeType;
      const { uid } = this.$route.params;

      if (!uid) {
        this.error = '잘못된 접근입니다. (ID 없음)';
        return;
      }

      if (type === 'league') {
        await this.loadLeagueMatchDetail(uid);
      } else if (type === 'guest') {
        await this.loadGuestDetail(uid);
      } else {
        await this.loadMatchDetail(uid);
      }
    } catch (err: unknown) {
      this.handleError(err);
    } finally {
      this.isLoading = false;
    }
  }

  private async loadMatchDetail(uid: string): Promise<void> {
    const response = await getMatchDetail(uid);
    this.detailData = response.data;

    const matchType = this.detailData?.matchType;
    if (matchType === 'FRIENDLY') {
      this.detailType = 'friendly';
    } else {
      this.detailType = 'free';
    }
  }

  private async loadGuestDetail(uid: string): Promise<void> {
    const response = await getGuestRecruitmentDetail(uid);
    this.detailData = response.data;
    this.detailType = 'guest';
    try {
      const res = await getMatchConfig();
      this.cancelDaysBeforeMatch = res.data?.cancelDaysBeforeMatch ?? 1;
    } catch (e) {
      // 기본값 유지
    }
  }

  private async handleCancelGuest(): Promise<void> {
    if (this.isCancellingGuest) return;
    const fee = this.detailData?.fee || 0;
    try {
      await this.$confirm(
        `경기 ${this.cancelDaysBeforeMatch}일 전까지만 취소할 수 있습니다.${fee > 0 ? ` 참가비 ${fee.toLocaleString()}원은 캐시로 환불됩니다.` : ''} 게스트 신청을 취소하시겠습니까?`,
        '게스트 신청 취소',
        { confirmButtonText: '취소하기', cancelButtonText: '닫기', type: 'warning' },
      );
    } catch {
      return;
    }
    this.isCancellingGuest = true;
    try {
      await cancelMyGuestApplication(this.matchUid);
      this.$message.success('게스트 신청이 취소되었습니다.');
      await this.loadDetail();
    } catch (e: any) {
      this.$message.error(e?.response?.data?.message || '취소 중 오류가 발생했습니다.');
    } finally {
      this.isCancellingGuest = false;
    }
  }

  private async loadLeagueMatchDetail(uid: string): Promise<void> {
    // 리그 경기 단건 조회
    const matchResponse = await getLeagueMatchDetail(uid);
    this.detailData = matchResponse.data;

    // 리그 메타(규칙 등) 로드
    const leagueUid = (this.$route.query.leagueUid as string) || this.detailData?.leagueUid || '';
    if (leagueUid) {
      try {
        const leagueResponse = await getLeagueDetail(leagueUid);
        this.leagueData = leagueResponse.data;
      } catch {
        // silent
      }
    }

    this.detailType = 'league';
  }

  private async handleLeagueResult(): Promise<void> {
    this.isSubmittingLeagueResult = true;
    try {
      await updateMatchResult({
        matchUid: this.matchUid,
        homeScore: this.leagueInputHomeScore,
        awayScore: this.leagueInputAwayScore,
      });
      this.$message.success('경기 결과가 입력되었습니다.');
      this.showLeagueResultModal = false;
      // 결과 반영을 위해 데이터 새로고침
      await this.loadLeagueMatchDetail(this.matchUid);
    } catch {
      this.$message.error('결과 입력 중 오류가 발생했습니다.');
    } finally {
      this.isSubmittingLeagueResult = false;
    }
  }

  private handleError(err: unknown): void {
    if (err instanceof Error) {
      this.error = err.message || '데이터를 불러오는데 실패했습니다.';
    } else {
      this.error = '알 수 없는 오류가 발생했습니다.';
    }

    if (process.env.NODE_ENV === 'development') {
      console.error('[MatchDetail Error]', err);
    }
  }

  private async handleApply(): Promise<void> {
    if (this.detailType === 'league') {
      await this.handleLeagueApply();
      return;
    }

    // 참가비 확인
    const fee = this.detailData?.fee || 0;

    // 친선/자유 매치인 경우 팀 UID 확인
    let applicantTeamUid = '';
    if (this.detailType === 'friendly' || this.detailType === 'free') {
      try {
        const teamsRes = await getMyTeams();
        const teamData = teamsRes.data;
        // /team/my는 단일 객체 또는 배열을 반환할 수 있음
        let teamUid = '';
        if (Array.isArray(teamData)) {
          teamUid = teamData.length > 0 ? teamData[0].uid : '';
        } else if (teamData && teamData.uid) {
          teamUid = teamData.uid;
        }
        if (!teamUid) {
          this.$alert(
            '소속된 팀이 없습니다. 팀을 먼저 생성하거나 가입해주세요.',
            '팀 없음',
            {
              confirmButtonText: '확인',
              type: 'warning',
            },
          );
          return;
        }
        applicantTeamUid = teamUid;
      } catch (err: any) {
        this.$message.error('팀 정보를 불러오지 못했습니다.');
        return;
      }
    }

    if (fee === 0) {
      // 무료 매치 확인 다이얼로그
      try {
        await this.$confirm(
          `정말 신청하시겠습니까?${this.contactNotice}`,
          '매치 신청',
          {
            confirmButtonText: '신청',
            cancelButtonText: '취소',
            type: 'info',
          },
        );
      } catch {
        return;
      }
    } else {
      // 캐시 잔액 확인
      try {
        const walletRes = await getWallet();
        const currentCash = walletRes.data?.balance || 0;

        if (currentCash < fee) {
          this.$alert(
            `캐시가 부족합니다.\n\n참가비: ${fee.toLocaleString()}원\n보유 캐시: ${currentCash.toLocaleString()}원\n부족 금액: ${(fee - currentCash).toLocaleString()}원`,
            '캐시 부족',
            {
              confirmButtonText: '확인',
              type: 'warning',
            },
          );
          return;
        }

        // 캐시 차감 확인 다이얼로그
        const remainCash = currentCash - fee;
        try {
          await this.$confirm(
            `참가비 ${fee.toLocaleString()}원이 차감됩니다.\n\n보유 캐시: ${currentCash.toLocaleString()}원\n차감 금액: -${fee.toLocaleString()}원\n결제 후 잔액: ${remainCash.toLocaleString()}원${this.contactNotice}`,
            '매치 참가비 결제',
            {
              confirmButtonText: '결제 후 신청',
              cancelButtonText: '취소',
              type: 'info',
            },
          );
        } catch {
          // 사용자가 취소
          return;
        }
      } catch (err: any) {
        this.$message.error('캐시 정보를 불러오지 못했습니다.');
        return;
      }
    }

    this.isApplying = true;

    try {
      if (this.detailType === 'guest') {
        await applyAsGuest({
          recruitmentUid: this.matchUid,
        });
        this.$message.success('게스트 신청이 완료되었습니다.');
      } else if (this.detailType === 'friendly' || this.detailType === 'free') {
        await applyToMatch({
          matchUid: this.matchUid,
          applicantTeamUid,
        });
        if (fee > 0) {
          this.$message.success(`매치 신청이 완료되었습니다. (${fee.toLocaleString()}원 차감)`);
        } else {
          this.$message.success('매치 신청이 완료되었습니다.');
        }
      }

      // 데이터 갱신
      await this.loadDetail();
    } catch (err: any) {
      const message = err?.response?.data?.message || '신청에 실패했습니다.';
      this.$message.error(message);
    } finally {
      this.isApplying = false;
    }
  }

  private async handleLeagueApply(): Promise<void> {
    if (!this.matchUid) {
      this.$message.error('경기 정보를 찾을 수 없습니다.');
      return;
    }

    const leagueName = this.detailData?.leagueName || this.leagueData?.name || '리그';

    try {
      await this.$confirm(
        `${leagueName} 경기에 참가 신청하시겠습니까?${this.contactNotice}`,
        '리그 경기 참가 신청',
        { confirmButtonText: '신청', cancelButtonText: '취소', type: 'info' },
      );
    } catch {
      return;
    }

    this.isApplying = true;
    try {
      await applyToLeagueMatch(this.matchUid);
      this.$message.success('리그 경기 참가 신청이 완료되었습니다.');
      await this.loadDetail();
    } catch (err: any) {
      const message = err?.response?.data?.message || '리그 경기 참가 신청에 실패했습니다.';
      this.$message.error(message);
    } finally {
      this.isApplying = false;
    }
  }

  private openMannerForParticipant(): void {
    this.mannerScore = 0;
    if (this.detailType === 'league') {
      const myTeamUid = this.detailData?.myTeamUid;
      const homeTeamUid = this.detailData?.homeTeamUid;
      const awayTeamUid = this.detailData?.awayTeamUid;
      if (myTeamUid && myTeamUid === homeTeamUid) {
        this.mannerRatedTeamUid = awayTeamUid || '';
        this.mannerRatedTeamName = this.detailData?.awayTeamName || '';
        this.mannerRatedTeamLogo = this.awayTeamLogo;
      } else {
        this.mannerRatedTeamUid = homeTeamUid || '';
        this.mannerRatedTeamName = this.detailData?.homeTeamName || '';
        this.mannerRatedTeamLogo = this.homeTeamLogo;
      }
    } else {
      this.mannerRatedTeamUid = this.detailData?.hostTeamUid || '';
      this.mannerRatedTeamName = this.hostTeamName;
      this.mannerRatedTeamLogo = this.hostTeamLogo;
    }
    this.showMannerModal = true;
  }

  private openLeagueResultEdit(): void {
    this.leagueInputHomeScore = this.detailData?.homeScore || 0;
    this.leagueInputAwayScore = this.detailData?.awayScore || 0;
    this.showLeagueResultModal = true;
  }

  private openCompleteModal(): void {
    // 위임받은 참석자가 먼저 입력한 스코어가 있으면 그대로 채워 둔다
    this.inputHomeScore = this.homeScore ?? 0;
    this.inputAwayScore = this.awayScore ?? 0;
    this.resultModalMode = 'complete';
    this.showResultModal = true;
  }

  private openScoreModal(): void {
    this.inputHomeScore = this.homeScore ?? 0;
    this.inputAwayScore = this.awayScore ?? 0;
    this.resultModalMode = 'score';
    this.showResultModal = true;
  }

  private async submitScoreOnly(): Promise<void> {
    if (this.isSubmittingResult) return;
    this.isSubmittingResult = true;
    try {
      await updateMatchScore(this.matchUid, { homeScore: this.inputHomeScore, awayScore: this.inputAwayScore });
      this.$message.success('스코어가 저장되었습니다.');
      this.showResultModal = false;
      await this.loadDetail();
    } catch (err: any) {
      this.$message.error(err?.response?.data?.message || '스코어 저장에 실패했습니다.');
    } finally {
      this.isSubmittingResult = false;
    }
  }

  private async onDelegateChange(value: string): Promise<void> {
    if (this.isAssigningDelegate) return;
    this.isAssigningDelegate = true;
    try {
      await assignScoreDelegate(this.matchUid, value || null);
      const picked = this.delegateCandidates.find((p: any) => p.uid === value);
      this.$message.success(picked ? `${picked.name}님에게 스코어 입력을 맡겼습니다. 알림을 보냈어요.` : '스코어 입력 위임을 해제했습니다.');
    } catch (err: any) {
      this.$message.error(err?.response?.data?.message || '스코어 입력 위임에 실패했습니다.');
    } finally {
      this.isAssigningDelegate = false;
      await this.loadDetail();
    }
  }

  private async submitMatchResult(): Promise<void> {
    this.isSubmittingResult = true;
    try {
      await completeMatch({
        matchUid: this.completeTargetMatchUid,
        homeScore: this.inputHomeScore,
        awayScore: this.inputAwayScore,
      });
      this.$message.success('경기 결과가 입력되었습니다.');
      this.showResultModal = false;

      // 데이터 갱신
      await this.loadDetail();
    } catch (err: any) {
      const message = err?.response?.data?.message || '경기 결과 입력에 실패했습니다.';
      this.$message.error(message);
    } finally {
      this.isSubmittingResult = false;
    }
  }

  private async submitMannerRating(): Promise<void> {
    if (this.mannerScore === 0) {
      this.$message.warning('매너 점수를 선택해주세요.');
      return;
    }
    this.isSubmittingManner = true;
    try {
      await rateTeamManner({
        matchUid: this.matchUid,
        ratedTeamUid: this.mannerRatedTeamUid,
        score: this.mannerScore,
      });
      this.$message.success('매너 점수가 기록되었습니다.');
      this.showMannerModal = false;
      if (this.detailData) {
        this.detailData.hasRatedManner = true;
      }
      await this.loadDetail();
    } catch (err: any) {
      const message = err?.response?.data?.message || '매너 점수 기록에 실패했습니다.';
      this.$message.error(message);
    } finally {
      this.isSubmittingManner = false;
    }
  }

  private openManagerScoreModal(): void {
    this.managerInputHomeScore = 0;
    this.managerInputAwayScore = 0;
    this.showManagerScoreModal = true;
  }

  private async handleManagerScoreSubmit(): Promise<void> {
    if (!this.matchUid) return;
    this.isSubmittingManagerScore = true;
    try {
      await submitLeagueMatchScore(this.matchUid, {
        homeScore: this.managerInputHomeScore,
        awayScore: this.managerInputAwayScore,
      });
      this.$message.success('점수가 제출되었습니다.');
      this.showManagerScoreModal = false;
      await this.loadDetail();
    } catch (err: any) {
      const message = err?.response?.data?.message || '점수 제출에 실패했습니다.';
      this.$message.error(message);
    } finally {
      this.isSubmittingManagerScore = false;
    }
  }
}
</script>

<style scoped>
/* 참여자 — 팀원/게스트 구분 (2026-12-15) */
.participant-group + .participant-group {
  margin-top: 18px;
  padding-top: 16px;
  border-top: 1px dashed #e3e6ef;
}

.participant-group-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.participant-kind-badge {
  display: inline-flex;
  align-items: center;
  padding: 4px 12px;
  border-radius: 999px;
  font-size: 15px;
  font-weight: 700;
  max-width: 260px;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.participant-kind-badge--member {
  background: #e8ecfb;
  color: #061da1;
}

.participant-kind-badge--guest {
  background: #fff1e6;
  color: #e5610a;
}

.participant-group-count {
  font-size: 15px;
  color: #888;
  font-weight: 600;
}

.participant-item.is-guest .participant-avatar {
  box-shadow: 0 0 0 2px #ffffff, 0 0 0 4px #ff8a3d;
}

.participant-kind-tag {
  margin-top: 4px;
  padding: 1px 8px;
  border-radius: 999px;
  font-size: 15px;
  font-weight: 700;
  line-height: 1.5;
}

.participant-kind-tag--member {
  background: #e8ecfb;
  color: #061da1;
}

.participant-kind-tag--guest {
  background: #fff1e6;
  color: #e5610a;
}

.team-intro-text {
  text-align: left;
  margin: 12px 0 0;
  padding: 12px 14px;
  background: #f5f6fa;
  border-radius: 10px;
  font-size: 15px;
  color: #444;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

/* 경기 스코어 · 입력 위임 (2026-12-15) */
.score-section-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 6px 0;
  font-size: 16px;
}

.score-section-label {
  color: #666;
}

.score-section-value {
  color: #111;
  font-weight: 700;
}

.score-delegate-picker {
  margin-top: 10px;
}

.score-delegate-picker .el-select {
  width: 100%;
}

.score-section-hint {
  margin: 6px 0 0;
  font-size: 15px;
  color: #888;
  line-height: 1.5;
}

.score-section-btn {
  width: 100%;
  margin-top: 12px;
  height: 46px;
  font-size: 16px;
  font-weight: 700;
  border-radius: 10px;
}

/* 상세페이지 본문 기본 굵기 — 굵기를 따로 주지 않은 글자도 한 단계 굵게(2026-12, 플랩 참고) */
.match-detail-page {
  font-weight: 500;
}

.match-detail-page {
  min-height: calc(var(--vh, 1vh) * 100);
  background: #f5f5f7;
  padding-bottom: calc(80px + var(--sab));
}

/* Loading / Error */
.loading-container {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: calc(var(--vh, 1vh) * 60);
  color: #999;
  font-size: 18px;
}

.loading-container i {
  font-size: 32px;
  margin-bottom: 12px;
}

.error-container {
  padding: 40px 20px;
  text-align: center;
}

/* Header */
.back-button {
  background: none;
  border: none;
  font-size: 25px;
  color: #333;
  cursor: pointer;
  padding: 4px;
}

.header-title {
  font-size: 21px;
  font-weight: 700;
  color: #333;
}

.header-right-placeholder {
  width: 30px;
}

/* Hero Section */
.hero-section {
  position: relative;
  width: 100%;
  height: 200px;
  overflow: hidden;
  margin-top:62px;
}

.hero-image {
  width: 100%;
  height: 100%;
}

.hero-image img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.hero-overlay {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  height: 80px;
  background: linear-gradient(transparent, rgba(0, 0, 0, 0.4));
}

.hero-badges {
  position: absolute;
  bottom: 12px;
  left: 16px;
  display: flex;
  gap: 8px;
}

.badge {
  padding: 4px 14px;
  border-radius: 4px;
  font-size: 16px;
  font-weight: 700;
  color: #fff;
}

.badge--type {
  background: #061da1;
}

.badge--format {
  background: rgba(255, 255, 255, 0.3);
  backdrop-filter: blur(4px);
}

/* Info Card */
.info-card {
  background: #fff;
  padding: 18px 20px;
}

.info-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  color: #333;
  margin-bottom: 6px;
}

.info-row:last-child {
  margin-bottom: 0;
}

.info-row i {
  color: #061da1;
  font-size: 20px;
  width: 18px;
  text-align: center;
  flex-shrink: 0;
}

.info-row--sub {
  padding-left: 26px;
  font-size: 17px;
  color: #888;
}

.info-row--fee {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px solid #f0f0f0;
}

.fee-value {
  font-size: 23px;
  font-weight: 800;
  color: #061da1;
}

.fee-label {
  font-size: 17px;
  color: #888;
  margin-left: 4px;
}

.status-chip {
  margin-left: auto;
  padding: 5px 14px;
  border-radius: 999px;
  font-size: 17px;
  font-weight: 700;
  color: #fff;
}

.status--active {
  background: #67c23a;
}

.status--inactive {
  background: #909399;
}

.status--progress {
  background: #e6a23c;
}

/* Section Block */
.section-block {
  background: #fff;
  margin-top: 10px;
  padding: 20px;
}

.section-title {
  font-size: 19px;
  font-weight: 700;
  color: #333;
  margin: 0 0 14px;
}

/* Versus Row (리그) */
.versus-row {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 10px 0 16px;
}

.versus-team {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  flex: 1;
}

.versus-logo {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  object-fit: cover;
  border: 2px solid #eee;
}

.versus-name {
  font-size: 17px;
  font-weight: 700;
  color: #333;
  text-align: center;
}

.versus-vs {
  font-size: 21px;
  font-weight: 800;
  color: #ccc;
  flex-shrink: 0;
  padding: 0 12px;
}

/* Match Host Card (친선/자유/게스트) */
.match-host-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-bottom: 14px;
  margin-bottom: 10px;
  border-bottom: 1px solid #f0f0f0;
}

.host-logo {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  object-fit: cover;
  border: 2px solid #eee;
}

.host-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.host-name {
  font-size: 19px;
  font-weight: 700;
  color: #333;
}

.host-manner {
  font-size: 16px;
  color: #061da1;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  background: #f0f2ff;
  padding: 2px 8px;
  border-radius: 10px;
  width: fit-content;
}

/* Info List (label-value rows) */
.info-list {
  display: flex;
  flex-direction: column;
}

.info-list-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 7px 0;
}

.info-list-label {
  font-size: 17px;
  color: #666;
}

.info-list-value {
  font-size: 17px;
  font-weight: 700;
  color: #333;
  text-align: right;
  max-width: 60%;
}

/* Participant Grid */
.participant-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, 64px);
  gap: 12px;
  justify-content: start;
}

.participant-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.participant-avatar {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 20px;
  font-weight: 700;
  overflow: hidden;
}

.participant-avatar-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 50%;
}

.participant-name {
  font-size: 15px;
  color: #555;
  text-align: center;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 64px;
}

.participant-team {
  font-size: 15px;
  color: #999;
  text-align: center;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 64px;
  margin-top: 2px;
}

.empty-participants {
  text-align: center;
  padding: 20px 0;
  font-size: 17px;
  color: #bbb;
}

/* Team-grouped participants (리그) */
.team-participant-group {
  padding: 12px 0 8px;
}

.team-participant-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.team-participant-logo {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  object-fit: cover;
  border: 1px solid #eee;
  flex-shrink: 0;
}

.team-participant-team-name {
  font-size: 17px;
  font-weight: 700;
  color: #333;
  flex: 1;
}

.team-participant-count {
  font-size: 16px;
  color: #888;
  background: #f0f2ff;
  padding: 2px 8px;
  border-radius: 10px;
}

.team-participant-divider {
  height: 1px;
  background: #f0f0f0;
  margin: 4px 0;
}

/* Accordion */
.accordion-section {
  background: #fff;
  margin-top: 10px;
}

.accordion-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 20px;
  cursor: pointer;
  font-size: 19px;
  font-weight: 700;
  color: #333;
  user-select: none;
}

.accordion-arrow {
  font-size: 18px;
  color: #999;
  transition: transform 0.25s ease;
}

.accordion-arrow.is-open {
  transform: rotate(180deg);
}

.accordion-body {
  padding: 0 20px 16px;
}

.accordion-text {
  font-size: 18px;
  color: #555;
  line-height: 1.6;
  white-space: pre-wrap;
}

/* Apply Button (static bottom, inside content flow) */
.apply-button-wrapper {
  padding: 16px;
  background: #fff;
  margin-top: 10px;
  margin-bottom: 20px;
}

.apply-button {
  width: 100%;
  height: 50px;
  border-radius: 10px;
  font-size: 20px;
  font-weight: 700;
  background: #061da1 !important;
  border-color: #061da1 !important;
  color: #fff !important;
}

.apply-button:hover {
  background: #0a25c4 !important;
  border-color: #0a25c4 !important;
}

.apply-button--closed {
  background: #ccc !important;
  border-color: #ccc !important;
  color: #fff !important;
}

.apply-button--closed:hover {
  background: #ccc !important;
  border-color: #ccc !important;
}

.apply-button--applied {
  background: #67c23a !important;
  border-color: #67c23a !important;
  color: #fff !important;
}

.apply-button--applied:hover {
  background: #67c23a !important;
  border-color: #67c23a !important;
}

/* 참여자 연락처 */
.participant-hint {
  margin: -4px 0 10px;
  font-size: 16px;
  color: #8a94b0;
}

.participant-item.is-clickable {
  cursor: pointer;
}

.participant-item.is-clickable .participant-avatar {
  box-shadow: 0 0 0 2px #061da1;
}

.contact-loading {
  text-align: center;
  font-size: 27px;
  padding: 20px 0;
}

.contact-head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
}

.contact-name {
  font-size: 21px;
  font-weight: 700;
  color: #1a2340;
}

.contact-role {
  font-size: 16px;
  color: #6b7699;
  margin-top: 2px;
}

.contact-list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.contact-list li {
  display: flex;
  justify-content: space-between;
  padding: 9px 0;
  border-bottom: 1px solid #f0f2fa;
  font-size: 18px;
}

.contact-list li span {
  color: #8a94b0;
}

.contact-list li b {
  color: #1a2340;
  font-weight: 700;
}

.contact-actions {
  display: flex;
  gap: 8px;
  margin-top: 14px;
}

.contact-btn {
  flex: 1;
  text-align: center;
  padding: 11px 0;
  border-radius: 10px;
  background: #061da1;
  color: #fff;
  font-weight: 700;
  font-size: 18px;
  text-decoration: none;
}

.contact-btn + .contact-btn {
  background: #fff;
  color: #061da1;
  border: 1px solid #061da1;
}

.contact-notice {
  margin: 12px 0 0;
  font-size: 15px;
  color: #aab2cc;
  text-align: center;
}

/* 신청 완료 + 신청 취소 나란히 */
.apply-button-row {
  display: flex;
  gap: 8px;
}

.apply-button-row .apply-button {
  flex: 1;
  margin-left: 0 !important;
}

.apply-button--cancel,
.apply-button--cancel:hover,
.apply-button--cancel:focus {
  background: #fff !important;
  border-color: #f56c6c !important;
  color: #f56c6c !important;
}

/* Manner Button */
.apply-button--manner {
  background: #f7b731 !important;
  border-color: #f7b731 !important;
  color: #fff !important;
}

.apply-button--manner:hover {
  background: #e5a82a !important;
  border-color: #e5a82a !important;
}

/* Complete Button */
.apply-button--complete {
  background: #e74c3c !important;
  border-color: #e74c3c !important;
  color: #fff !important;
}

.apply-button--complete:hover {
  background: #c0392b !important;
  border-color: #c0392b !important;
}

/* ==================== Match Result Modal ==================== */
.result-modal {
  text-align: center;
  padding: 10px 0;
}

.result-modal-title {
  font-size: 21px;
  font-weight: 700;
  color: #333;
  margin-bottom: 8px;
}

.result-modal-date {
  font-size: 17px;
  color: #888;
  margin-bottom: 2px;
}

.result-modal-stadium {
  font-size: 17px;
  color: #888;
  margin-bottom: 20px;
}

.result-modal-versus {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16px;
  margin-bottom: 24px;
}

.result-team {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  min-width: 80px;
}

.result-team-logo {
  width: 52px;
  height: 52px;
  border-radius: 50%;
  object-fit: cover;
  border: 2px solid #eee;
}

.result-team-name {
  font-size: 17px;
  font-weight: 700;
  color: #333;
}

.result-vs {
  font-size: 21px;
  font-weight: 800;
  color: #061da1;
}

.result-score-input {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16px;
  margin-bottom: 24px;
}

.score-team {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}

.score-team-label {
  font-size: 17px;
  font-weight: 700;
  color: #555;
  text-align: center;
  max-width: 100px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.result-modal-team-single {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  margin-bottom: 20px;
}

.score-control {
  display: flex;
  align-items: center;
  gap: 12px;
}

.score-value {
  font-size: 36px;
  font-weight: 800;
  color: #333;
  min-width: 40px;
  text-align: center;
}

.score-divider {
  font-size: 28px;
  font-weight: 700;
  color: #ccc;
}

.result-submit-btn {
  width: 100%;
  height: 46px;
  border-radius: 10px;
  font-size: 19px;
  font-weight: 700;
  background: #061da1 !important;
  border-color: #061da1 !important;
}

/* ==================== Manner Rating Modal ==================== */
.manner-modal {
  text-align: center;
  padding: 10px 0;
}

.manner-modal-title {
  font-size: 21px;
  font-weight: 700;
  color: #333;
  margin-bottom: 12px;
}

.manner-modal-desc {
  font-size: 17px;
  color: #666;
  line-height: 1.5;
  margin-bottom: 20px;
  padding: 0 10px;
}

.manner-modal-team {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  margin-bottom: 24px;
}

.manner-team-logo {
  width: 60px;
  height: 60px;
  border-radius: 50%;
  object-fit: cover;
  border: 2px solid #eee;
}

.manner-team-name {
  font-size: 19px;
  font-weight: 700;
  color: #333;
}

.manner-stars {
  display: flex;
  justify-content: center;
  gap: 8px;
  margin-bottom: 8px;
}

.manner-star {
  font-size: 36px;
  color: #ddd;
  cursor: pointer;
  transition: color 0.15s ease;
}

.manner-star.active {
  color: #f7b731;
}

.manner-score-text {
  font-size: 20px;
  font-weight: 700;
  color: #f7b731;
  margin-bottom: 24px;
}

.manner-submit-btn {
  width: 100%;
  height: 46px;
  border-radius: 10px;
  font-size: 19px;
  font-weight: 700;
  background: #061da1 !important;
  border-color: #061da1 !important;
}

.score-input-section {
  padding: 8px 0;
}

.score-input-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.score-team-name {
  font-size: 19px;
  font-weight: 700;
  color: #333;
  flex: 1;
}

.manager-score-notice {
  font-size: 16px;
  color: #e6a23c;
  margin-top: 4px;
}

</style>
