<template>
  <div class="main league-page team-page-view" :class="{ 'non-owner': !isOwner }">
    <div class="background-wave"></div>
    <!-- Content -->
    <div class="content">
      <!-- Team Header (Centered) -->
      <div class="team-profile-section">
        <div class="team-profile-logo-wrap">
          <img
            :src="(teamInfo.logoUrl || defaultLogo) | thumb"
            :alt="teamInfo.name"
            class="team-profile-logo"
          >
        </div>
        <h2 class="team-profile-name">{{ teamInfo.name || '팀 이름' }}</h2>
        <p class="team-profile-owner">{{ teamInfo.ownerName || '운영자' }} ({{ myRoleLabel }})</p>
        <div v-if="isOwner" class="team-profile-buttons">
          <button class="team-btn team-btn-outline" @click="goToDashboard">
            대시 보드
          </button>
          <button class="team-btn team-btn-primary" @click="goToTeamSettings">
            팀 설정
          </button>
        </div>
      </div>
    </div>

    <!-- Tab Section (흰색 영역 - 토글) -->
    <div
      class="league-section"
      :class="{ 'expanded': isExpanded, 'dragging': isDragging }"
      :style="sectionStyle"
      @touchstart="onDragStart"
      @mousedown="onDragStart"
    >
      <div
        class="league-section-handle"
        @touchstart.prevent="onDragStart"
        @mousedown.prevent="onDragStart"
      >
        <div class="handle-bar"></div>
      </div>
      <div class="league-section-content">
        <!-- 구단주 Info Bar -->
        <div class="team-owner-bar">
          <span class="owner-bar-text">
            구단주 : {{ ownerSponsorName || '모집중' }} ({{ teamInfo.name || '팀명' }})
          </span>
          <span class="owner-bar-link" @click="showOwnerInfo">구단주 정보</span>
        </div>
        <!-- Tab Nav -->
        <div class="team-tab-nav">
          <div
            v-for="tab in tabs"
            :key="tab.key"
            class="team-tab-item"
            :class="{ 'active': activeTab === tab.key }"
            @click="activeTab = tab.key"
          >
            {{ tab.label }}
          </div>
        </div>

        <!-- ========== 커뮤니티 Tab ========== -->
        <div v-show="activeTab === 'community'" class="team-tab-content community-tab">
          <!-- 공지사항 카드 -->
          <div v-if="noticePosts.length > 0" class="notice-card">
            <div class="notice-card-header">
              <span class="notice-icon">📢</span>
              <span class="notice-title">공지사항</span>
            </div>
            <div
              v-for="notice in noticePosts"
              :key="'notice-' + notice.uid"
              class="notice-content"
              @click="togglePostExpand(notice.uid)"
            >
              <p class="notice-text">{{ notice.title }}</p>
              <p v-if="expandedPostUid === notice.uid && notice.content" class="notice-desc">{{ notice.content }}</p>
              <div
                v-if="expandedPostUid === notice.uid && currentUserUid && !notice.hasAuthority"
                class="post-actions notice-actions"
              >
                <span class="post-action-btn" @click.stop="openReportDialog('POST', notice)">신고</span>
                <span class="post-action-btn delete" @click.stop="confirmBlockUser(notice.userUid, notice.writer)">차단</span>
              </div>
            </div>
          </div>

          <!-- 게시글 목록 -->
          <div v-if="communityPosts.length === 0 && noticePosts.length === 0" class="empty-state">
            <i class="el-icon-document"></i>
            <p>등록된 게시글이 없습니다.</p>
          </div>
          <div v-else class="community-feed">
            <div
              v-for="post in regularPosts"
              :key="post.uid"
              class="community-post-card"
              :class="{ 'expanded': expandedPostUid === post.uid }"
            >
              <div class="post-header" @click="togglePostExpand(post.uid)">
                <div class="post-writer-info">
                  <span class="post-writer-dot">●</span>
                  <span class="post-writer-name">{{ post.writer }}</span>
                </div>
                <span class="post-date">{{ formatDateTime(post.createDate) }}</span>
              </div>
              <div class="post-body" @click="togglePostExpand(post.uid)">
                <p class="post-content-text">{{ post.title }}</p>
                <p v-if="post.content" class="post-content-desc">{{ post.content }}</p>
                <div v-if="getPostImage(post)" class="post-image-wrap">
                  <img :src="getPostImage(post)" alt="게시글 이미지" class="post-image" loading="lazy">
                </div>
              </div>
              <div class="post-footer">
                <div class="post-reactions">
                  <span
                    class="reaction-item like-btn"
                    :class="{ 'liked': post.likeStatus }"
                    @click.stop="toggleLike(post)"
                  >
                    <i :class="post.likeStatus ? 'el-icon-star-on' : 'el-icon-star-off'"></i>
                    {{ post.likeCount || 0 }}
                  </span>
                  <span class="reaction-item" @click.stop="togglePostExpand(post.uid)">
                    <i class="el-icon-chat-dot-round"></i>
                    {{ post.commentCount || 0 }}
                  </span>
                </div>
                <div v-if="post.hasAuthority" class="post-actions">
                  <span class="post-action-btn" @click.stop="editPost(post)">수정</span>
                  <span class="post-action-btn delete" @click.stop="confirmDeletePost(post)">삭제</span>
                </div>
                <div v-else-if="currentUserUid" class="post-actions">
                  <span class="post-action-btn" @click.stop="openReportDialog('POST', post)">신고</span>
                  <span class="post-action-btn delete" @click.stop="confirmBlockUser(post.userUid, post.writer)">차단</span>
                </div>
              </div>

              <!-- 확장 댓글 영역 -->
              <transition name="slide-fade">
                <div v-if="expandedPostUid === post.uid" class="post-comments-section">
                  <div class="comments-divider"></div>
                  <div v-if="postComments[post.uid] && postComments[post.uid].length > 0" class="comments-list">
                    <div
                      v-for="comment in postComments[post.uid]"
                      :key="comment.uid"
                      class="comment-item"
                    >
                      <div class="comment-header">
                        <span class="comment-writer">{{ comment.writer }}</span>
                        <span class="comment-date">{{ formatDateTime(comment.createDate) }}</span>
                        <div
                          v-if="comment.isMine && editingCommentUid !== comment.uid"
                          class="comment-actions"
                        >
                          <span
                            class="comment-action-btn"
                            @click.stop="startEditComment(comment)"
                          >수정</span>
                          <span
                            class="comment-action-btn delete"
                            @click.stop="confirmDeleteComment(comment, post.uid)"
                          >삭제</span>
                        </div>
                        <div
                          v-else-if="currentUserUid && !comment.isMine"
                          class="comment-actions"
                        >
                          <span
                            class="comment-action-btn"
                            @click.stop="openReportDialog('COMMENT', comment, post.uid)"
                          >신고</span>
                          <span
                            class="comment-action-btn delete"
                            @click.stop="confirmBlockUser(comment.userUid, comment.writer)"
                          >차단</span>
                        </div>
                      </div>
                      <template v-if="editingCommentUid === comment.uid">
                        <textarea
                          v-model="editingCommentText"
                          class="comment-edit-input"
                        />
                        <div class="comment-edit-actions">
                          <button
                            class="comment-edit-confirm"
                            @click.stop="submitEditComment(comment, post.uid)"
                          >확인</button>
                          <button
                            class="comment-edit-cancel"
                            @click.stop="cancelEditComment"
                          >취소</button>
                        </div>
                      </template>
                      <p v-else class="comment-text">{{ comment.contents }}</p>
                    </div>
                  </div>
                  <div v-else class="no-comments">
                    <span>댓글이 없습니다.</span>
                  </div>
                  <div v-if="isMember || isOwner" class="comment-input-row">
                    <input
                      v-model="commentTexts[post.uid]"
                      type="text"
                      placeholder="댓글을 입력하세요..."
                      class="comment-input"
                      @keyup.enter="submitComment(post.uid)"
                    >
                    <button
                      class="comment-submit-btn"
                      :disabled="!commentTexts[post.uid]"
                      @click="submitComment(post.uid)"
                    >
                      전송
                    </button>
                  </div>
                </div>
              </transition>
            </div>
          </div>

          <!-- 글쓰기 버튼 (모든 팀원) -->
          <div v-if="isMember || isOwner" class="community-write-btn" @click="openWriteModal">
            <i class="el-icon-edit"></i>
            <span>글쓰기</span>
          </div>
        </div>

        <!-- ========== 매치경기 Tab ========== -->
        <div v-show="activeTab === 'match'" class="team-tab-content match-tab">
          <div class="match-filter-row">
            <span
              class="match-filter-tag"
              :class="{ 'active': matchFilter === 'ALL' }"
              @click="matchFilter = 'ALL'"
            >전체</span>
            <span
              class="match-filter-tag"
              :class="{ 'active': matchFilter === 'FRIENDLY' }"
              @click="matchFilter = 'FRIENDLY'"
            >친선경기</span>
            <span
              class="match-filter-tag"
              :class="{ 'active': matchFilter === 'FREE' }"
              @click="matchFilter = 'FREE'"
            >자체경기</span>
            <span
              v-if="isOwner"
              class="match-filter-tag"
              :class="{ 'active': matchFilter === 'GUEST' }"
              @click="matchFilter = 'GUEST'"
            >게스트 모집</span>
          </div>
          <!-- 게스트 모집이 아닌 경우 (매치 카드) -->
          <div v-if="matchFilter !== 'GUEST'">
            <div v-if="filteredMatches.length === 0" class="empty-state">
              <i class="el-icon-football"></i>
              <p>매치 경기가 없습니다.</p>
            </div>
            <div v-else class="match-card-list">
              <div
                v-for="match in filteredMatches"
                :key="match.uid"
                class="match-card"
                :class="{ 'completed': match.status === 'COMPLETED', 'cancelled': match.status === 'CANCELLED' }"
                @click="goToMatchDetail(match)"
              >
                <div class="match-card-badges">
                  <div class="badge-list">
                    <span class="match-badge format-badge">{{ getMatchFormatLabel(match.matchFormat) }}</span>
                    <span
                      class="match-badge type-badge"
                      :class="match.matchType === 'FRIENDLY' ? 'friendly' : 'free'"
                    >
                      {{ match.matchType === 'FRIENDLY' ? '친선 경기' : '자체 경기' }}
                    </span>
                    <span v-if="match.status === 'CANCELLED'" class="match-badge status-badge cancelled">
                      취소됨
                    </span>
                  </div>
                  <div
                    v-if="(isOwner || isManager) && match.status === 'RECRUITING'"
                    class="match-more-wrap"
                    @click.stop
                  >
                    <button class="match-more-btn" @click.stop="toggleMatchMenu(match.uid)">
                      <i class="el-icon-more"></i>
                    </button>
                    <ul v-if="openMenuMatchUid === match.uid" class="match-more-menu">
                      <li @click.stop="handleMatchMenuCommand('edit', match)">수정</li>
                      <li class="danger" @click.stop="handleMatchMenuCommand('delete', match)">삭제</li>
                    </ul>
                  </div>
                </div>
                <div class="match-card-datetime">
                  {{ match.matchDate }} ({{ match.matchDay }}) {{ hhmm(match.matchTime) }}
                </div>
                <div class="match-card-bottom">
                  <div class="match-card-venue">
                    {{ match.stadiumName }}
                    <i class="el-icon-arrow-right"></i>
                  </div>
                  <div class="match-card-right">
                    <span class="match-fee-tag" :class="match.fee > 0 ? 'paid' : 'free'">
                      {{ match.fee > 0 ? (match.fee).toLocaleString() + '원' : '무료' }}
                    </span>
                    <div class="match-card-recruit">
                      <span class="recruit-dot"></span>
                      <span class="recruit-count">{{ (match.teamMemberCount || 0) + (match.guestCurrentMembers || 0) }}/{{ match.maxPlayers || 0 }}</span>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- 게스트 모집 탭 -->
          <div v-else>
            <div v-if="guestRecruitments.length === 0" class="empty-state">
              <i class="el-icon-user"></i>
              <p>게스트 모집이 없습니다.</p>
            </div>
            <div v-else class="guest-card-list">
              <div
                v-for="recruitment in guestRecruitments"
                :key="recruitment.uid"
                class="guest-card"
                :class="{ 'completed': recruitment.status === 'COMPLETED' }"
              >
                <div class="guest-card-header">
                  <div class="guest-card-title-wrap">
                    <h3 class="guest-card-title">{{ recruitment.stadiumName }}</h3>
                    <span
                      class="guest-status-badge"
                      :class="getGuestStatusClass(recruitment.status)"
                    >
                      {{ getGuestStatusLabel(recruitment.status) }}
                    </span>
                  </div>
                  <div
                    v-if="isOwner"
                    class="guest-more-wrap"
                    @click.stop
                  >
                    <button class="guest-more-btn" @click.stop="toggleGuestMenu(recruitment.uid)">
                      <i class="el-icon-more"></i>
                    </button>
                    <ul v-if="openMenuGuestUid === recruitment.uid" class="guest-more-menu">
                      <li class="danger" @click.stop="handleGuestMenuCommand('delete', recruitment)">취소</li>
                    </ul>
                  </div>
                </div>
                <div class="guest-card-info">
                  <div class="guest-info-row">
                    <span class="guest-info-label">날짜</span>
                    <span class="guest-info-value">{{ formatGuestDate(recruitment.matchDate) }} {{ hhmm(recruitment.matchTime) }}</span>
                  </div>
                  <div class="guest-info-row">
                    <span class="guest-info-label">포지션</span>
                    <span class="guest-info-value">{{ getPositionLabel(recruitment.positionType) }}</span>
                  </div>
                  <div class="guest-info-row">
                    <span class="guest-info-label">모집현황</span>
                    <span class="guest-info-value guest-recruit-status">
                      {{ recruitment.currentGuests }}/{{ recruitment.maxGuests }}명
                    </span>
                  </div>
                  <div v-if="recruitment.fee" class="guest-info-row">
                    <span class="guest-info-label">참가비</span>
                    <span class="guest-info-value">{{ (recruitment.fee || 0).toLocaleString() }}원</span>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- ========== 리그경기 Tab ========== -->
        <div v-show="activeTab === 'league'" class="team-tab-content league-tab">
          <div v-if="teamLeagues.length === 0" class="empty-state">
            <i class="el-icon-trophy"></i>
            <p>참가 중인 리그가 없습니다.</p>
          </div>
          <div v-else>
            <!-- League Selector -->
            <div v-if="teamLeagues.length > 1" class="league-selector-row">
              <el-select
                v-model="selectedLeagueUid"
                placeholder="리그 선택"
                size="small"
                :popper-append-to-body="false"
              >
                <el-option
                  v-for="league in teamLeagues"
                  :key="league.uid"
                  :label="league.name"
                  :value="league.uid"
                ></el-option>
              </el-select>
            </div>

            <!-- Standings Table -->
            <div class="league-standings" v-if="leagueStandings.length > 0">
              <div class="standings-table">
                <table>
                  <thead>
                    <tr>
                      <th class="rank-th"></th>
                      <th class="team-th"></th>
                      <th>경기</th>
                      <th>승점</th>
                      <th>승</th>
                      <th>무</th>
                      <th>패</th>
                      <th>득</th>
                      <th>실</th>
                      <th>차</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr
                      v-for="(standing, idx) in leagueStandings"
                      :key="idx"
                      :class="{ 'my-team-row': standing.teamUid === teamUid }"
                    >
                      <td class="rank-cell">{{ standing.ranking || (idx + 1) }}</td>
                      <td class="team-name-cell">
                        <img
                          :src="resolveLogo(standing.teamLogoUrl) | thumb"
                          class="standings-team-logo"
                          :alt="standing.teamName"
                        >
                        <span>{{ standing.teamName }}</span>
                      </td>
                      <td>{{ standing.played }}</td>
                      <td class="points-cell">{{ standing.points }}</td>
                      <td>{{ standing.wins }}</td>
                      <td>{{ standing.draws }}</td>
                      <td>{{ standing.losses }}</td>
                      <td>{{ standing.goalsFor }}</td>
                      <td>{{ standing.goalsAgainst }}</td>
                      <td>{{ standing.goalDifference }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>

            <!-- Action Buttons -->
            <div class="league-action-buttons">
              <button class="league-action-btn" @click="goToLeagueSchedule">
                전체 일정
              </button>
              <button class="league-action-btn outline" @click="goToTeamLeagueStatus">
                리그 현황
              </button>
              <!-- <button class="league-action-btn link" @click="goToTeamLeagueStatus">
                팀 리그 현황 보기
              </button> -->
            </div>

            <!-- 팀 리그 일정 -->
            <div class="league-schedule-section" v-if="leagueSchedule.length > 0">
              <h4 class="sub-section-title">팀 리그 일정</h4>
              <div
                v-for="(lm, idx) in leagueSchedule"
                :key="idx"
                class="league-match-card"
                @click="goToLeagueMatchDetail(lm)"
              >
                <div class="league-match-date">
                  {{ formatLeagueMatchDate(lm.matchDate) }} {{ hhmm(lm.matchTime) }}
                </div>
                <div class="league-match-venue">
                  {{ lm.stadiumName || '' }}
                </div>
                <div class="league-match-teams">
                  <div class="lm-team">
                    <img
                      :src="resolveLogo(lm.homeTeamLogoUrl) | thumb"
                      class="lm-team-logo"
                      :alt="lm.homeTeamName"
                    >
                    <span class="lm-team-name">{{ lm.homeTeamName }}</span>
                  </div>
                  <div class="lm-center">
                    <span v-if="lm.status === 'COMPLETED'" class="lm-score">
                      {{ lm.homeScore }} - {{ lm.awayScore }}
                    </span>
                    <span v-else class="lm-vs">VS</span>
                  </div>
                  <div class="lm-team">
                    <img
                      :src="resolveLogo(lm.awayTeamLogoUrl) | thumb"
                      class="lm-team-logo"
                      :alt="lm.awayTeamName"
                    >
                    <span class="lm-team-name">{{ lm.awayTeamName }}</span>
                  </div>
                  <i class="el-icon-arrow-right lm-arrow"></i>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- ========== 회원정보 Tab ========== -->
        <div v-show="activeTab === 'members'" class="team-tab-content members-tab">
          <!-- 회원 통계 -->
          <div class="members-stats">
            <p class="stat-line">
              <span class="stat-bullet">·</span>
              전체 회원수 : {{ members.length }}명
              (남자 {{ memberStats.male }}명 / 여자 {{ memberStats.female }}명)
            </p>
            <p class="stat-line">
              <span class="stat-bullet">·</span>
              평균 나이 : {{ memberStats.avgAge > 0 ? `${memberStats.avgAge}세` : '-' }}
            </p>
          </div>

          <div v-if="members.length === 0" class="empty-state">
            <i class="el-icon-user"></i>
            <p>팀원이 없습니다.</p>
          </div>
          <div v-else class="members-list">
            <div
              v-for="member in sortedMembers"
              :key="member.uid"
              class="member-item"
              @click="goToMemberDetail(member)"
            >
              <img
                :src="(member.profileImageUrl || defaultAvatar) | thumb"
                :alt="member.userName"
                class="member-avatar"
              >
              <div class="member-info">
                <div class="member-name-row">
                  <span
                    v-if="member.role === 'OWNER'"
                    class="member-role-badge role-owner"
                  >운영자</span>
                  <span
                    v-else
                    class="member-role-badge role-member"
                  >구단원</span>
                  <span class="member-name">{{ member.userName }}</span>
                  <span
                    v-if="member.status === 'LEAVE_PENDING'"
                    class="member-leave-badge"
                  >탈퇴 신청 중</span>
                </div>
              </div>
              <div class="member-go-arrow" @click.stop="goToMemberDetail(member)">
                <span class="go-arrow-icon">»</span>
              </div>
            </div>
          </div>
        </div>

        <!-- ========== 광고내역 Tab ========== -->
        <div v-show="activeTab === 'sponsorship'" class="team-tab-content sponsorship-tab">
          <!-- 배너 목록 -->
          <div v-if="teamBanners.length > 0" class="sponsor-banner-area">
            <div class="sponsor-banner-list">
              <template v-for="banner in teamBanners">
                <div
                  v-for="(imageUrl, idx) in (banner.imageUrls || [])"
                  :key="`${banner.uid}-${idx}`"
                  class="sponsor-banner-item"
                >
                  <img :src="imageUrl" class="sponsor-banner-img" />
                </div>
                <p
                  v-if="banner.description"
                  :key="`desc-${banner.uid}`"
                  class="sponsor-banner-desc"
                >{{ banner.description }}</p>
              </template>
            </div>
          </div>
          <!-- 광고 멤버 리스트 -->
          <div v-if="sponsorships.length === 0" class="empty-state">
            <i class="el-icon-present"></i>
            <p>광고 내역이 없습니다.</p>
          </div>
          <div v-else class="sponsor-member-list">
            <div
              v-for="sp in sponsorships"
              :key="sp.uid"
              class="sponsor-member-item"
              @click="goToSponsorDetail(sp)"
            >
              <img
                :src="sp.sponsorProfileUrl || defaultAvatar"
                :alt="sp.sponsorName"
                class="sponsor-avatar"
              >
              <span
                v-if="sp.sponsorshipType === 'REGULAR'"
                class="sponsor-role-badge badge-regular"
              >정기</span>
              <span class="sponsor-member-name">{{ sp.sponsorName || '익명' }}</span>
              <span class="sponsor-member-amount">{{ (sp.amount || 0).toLocaleString() }}원</span>
              <span class="sponsor-member-message">{{ sp.message || '' }}</span>
              <span class="sponsor-member-date">{{ formatDate(sp.createdDate) }}</span>
              <span class="go-arrow-icon">»</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- FAB + Button (Owner only) -->
    <div v-if="isOwner" class="team-fab" @click="showActionModal = true">
      <i class="el-icon-plus"></i>
    </div>

    <!-- 구단주 정보 모달 -->
    <transition name="fade">
      <div v-if="ownerInfoVisible" class="action-modal-overlay" @touchmove.self.prevent @click.self="ownerInfoVisible = false">
        <transition name="slide-up">
          <div v-if="ownerInfoVisible" class="action-modal-sheet">
            <div class="action-modal-header">
              <span class="action-modal-title">구단주 정보</span>
              <i class="el-icon-close action-modal-close" @click="ownerInfoVisible = false"></i>
            </div>
            <div class="action-modal-body">
              <div v-if="ownerSponsor" class="owner-info-card">
                <img
                  :src="ownerSponsor.sponsorProfileUrl || defaultAvatar"
                  class="owner-info-avatar"
                  alt="구단주"
                >
                <div class="owner-info-name">{{ ownerSponsor.sponsorName || '구단주' }}</div>
                <div class="owner-info-stat">
                  <span class="owner-stat-label">총 광고금액</span>
                  <span class="owner-stat-value">{{ (ownerSponsor.totalSponsorAmount || 0).toLocaleString() }}원</span>
                </div>
                <div class="owner-info-stat">
                  <span class="owner-stat-label">광고횟수</span>
                  <span class="owner-stat-value">{{ ownerSponsor.sponsorCount || 0 }}회</span>
                </div>
                <div class="owner-info-stat">
                  <span class="owner-stat-label">가입일</span>
                  <span class="owner-stat-value">{{ formatDate(ownerSponsor.joinDate) }}</span>
                </div>
              </div>
              <div v-else class="owner-info-empty">
                <div class="owner-info-empty-icon">🔍</div>
                <div class="owner-info-empty-text">구단주 모집중입니다</div>
                <div class="owner-info-empty-desc">아직 구단주가 없어요. 첫 번째 구단주가 되어보세요!</div>
              </div>
            </div>
          </div>
        </transition>
      </div>
    </transition>

    <!-- Action Modal (Bottom Sheet) -->
    <transition name="fade">
      <div v-if="showActionModal" class="action-modal-overlay" @touchmove.self.prevent @click.self="showActionModal = false">
        <transition name="slide-up">
          <div v-if="showActionModal" class="action-modal-sheet">
            <div class="action-modal-header">
              <span class="action-modal-title">무엇을 하시겠습니까?</span>
              <i class="el-icon-close action-modal-close" @click="showActionModal = false"></i>
            </div>
            <div class="action-modal-body">
              <button class="action-modal-btn" @click="handleAction('match')">
                매치 일정 만들기
              </button>
              <button class="action-modal-btn" @click="handleAction('guest')">
                게스트 모집하기
              </button>
              <button class="action-modal-btn" @click="handleAction('recruit')">
                {{ teamInfo && teamInfo.recruitingMembers ? '회원 모집 종료하기' : '신규 회원 모집하기' }}
              </button>
              <button class="action-modal-btn" @click="handleAction('invite')">
                초대 링크 복사하기
              </button>
            </div>
          </div>
        </transition>
      </div>
    </transition>

    <!-- 글쓰기 모달 -->
    <transition name="fade">
      <div v-if="showWriteModal" class="write-modal-overlay" @touchmove.self.prevent @click.self="closeWriteModal">
        <transition name="slide-up">
          <div v-if="showWriteModal" class="write-modal-sheet">
            <div class="write-modal-header">
              <span class="write-modal-title">{{ editingPost ? '게시글 수정' : '게시글 작성' }}</span>
              <i class="el-icon-close write-modal-close" @click="closeWriteModal"></i>
            </div>
            <div class="write-modal-body">
              <div class="write-field">
                <input
                  v-model="writeForm.title"
                  type="text"
                  placeholder="제목을 입력하세요"
                  class="write-input"
                >
              </div>
              <div class="write-field">
                <textarea
                  v-model="writeForm.content"
                  placeholder="내용을 입력하세요"
                  class="write-textarea"
                  rows="6"
                ></textarea>
              </div>
              <div v-if="isOwner || isManager" class="write-notice-field">
                <label class="notice-checkbox">
                  <input v-model="writeForm.isNotice" type="checkbox">
                  <span>📢 공지사항으로 등록</span>
                </label>
              </div>
              <div v-if="!writeForm.isNotice" class="write-image-field">
                <div v-if="writeForm.imagePreview" class="write-image-preview">
                  <img :src="writeForm.imagePreview" alt="미리보기">
                  <span class="remove-image" @click="removeImage">
                    <i class="el-icon-close"></i>
                  </span>
                </div>
                <label v-else class="write-image-upload">
                  <i class="el-icon-picture-outline"></i>
                  <span>이미지 첨부 (1장)</span>
                  <input
                    type="file"
                    accept="image/*"
                    style="display:none"
                    @change="handleImageUpload"
                  >
                </label>
              </div>
            </div>
            <div class="write-modal-footer">
              <button class="write-cancel-btn" @click="closeWriteModal">취소</button>
              <button
                class="write-submit-btn"
                :disabled="!writeForm.title"
                @click="submitWriteForm"
              >
                {{ editingPost ? '수정' : '등록' }}
              </button>
            </div>
          </div>
        </transition>
      </div>
    </transition>

    <!-- 게시글/댓글 신고 (App Store 심사 1.2) -->
    <el-dialog
      title="신고하기"
      :visible.sync="reportDialogVisible"
      width="90%"
      custom-class="report-dialog"
      append-to-body
    >
      <p class="report-guide">신고 사유를 선택해주세요. 신고한 글은 바로 숨겨지고, 운영팀이 24시간 이내에 확인합니다.</p>
      <el-radio-group v-model="reportReason" class="report-reasons">
        <el-radio
          v-for="reason in reportReasons"
          :key="reason"
          :label="reason"
        >
          {{ reason }}
        </el-radio>
      </el-radio-group>
      <el-input
        v-if="reportReason === '기타'"
        v-model="reportDetail"
        type="textarea"
        :rows="3"
        maxlength="500"
        placeholder="신고 사유를 입력해주세요"
      />
      <el-checkbox v-model="reportBlockUser" class="report-block-check">
        이 사용자 차단하기 (이 사용자의 글과 댓글이 더 이상 보이지 않아요)
      </el-checkbox>
      <span slot="footer">
        <el-button @click="reportDialogVisible = false">취소</el-button>
        <el-button
          type="danger"
          :loading="reportSubmitting"
          :disabled="!reportReason"
          @click="submitReport"
        >
          신고
        </el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script lang="ts">
import { hhmm } from '@/utils/time';
import {
  Vue, Component, Watch, Prop,
} from 'vue-property-decorator';
import {
  getTeamDetail, getTeamMembers, getTeamByCode,
  checkMembershipStatus, getMyTeams, stopRecruitment,
} from '@/api/team';
import { getMyTeamMatches, deleteMatch } from '@/api/match';
import {
  getLeaguesByTeam, getLeagueStandings, getLeagueAllMatches,
} from '@/api/league';
import {
  getTeamSponsorships,
  getTeamSponsorshipSummary,
} from '@/api/cash';
import {
  getTeamRecruitments, cancelGuestRecruitment,
} from '@/api/guest';
import { getTeamBanners } from '@/api/sponsor';
import {
  getTeamPosts, addTeamPost, updateTeamPost,
  deleteTeamPost, likeTeamPost,
} from '@/api/teamPost';
import {
  getComments, addComment, updateComment, deleteComment,
} from '@/api/comment';
import { getUserInfo } from '@/api/user';
import { reportContent, blockUser, ReportTargetType } from '@/api/report';
import { uploadFile } from '@/api/attachedFile';
import { fileUrl, THUMB } from '@/utils/fileUrl';
import { byNearest, matchTimestamp } from '@/utils/sortByNearest';

interface TabItem {
  key: string
  label: string
}

interface WriteForm {
  title: string
  content: string
  imagePreview: string
  imageFileUid: string
  isNotice: boolean
}

interface MemberStats {
  total: number
  male: number
  female: number
  avgAge: number
}

@Component({
  components: {},
})
export default class TeamPage extends Vue {
  private hhmm = hhmm;

  @Prop({ default: '' }) private selectedRegion!: string

  // Layout state
  private isExpanded = false

  private isDragging = false

  private fromHandle = false

  /** 끌기 시작 위치 — 손잡이를 거의 움직이지 않고 떼면 누른 것으로 본다 */
  private dragStartSectionTop: number | null = null

  private dragStartY = 0

  private dragStartTop = 0

  private sectionTop: number | null = null

  private collapsedTop = 280

  private expandedTop = 80

  // Team state
  private teamUid = ''

  private activeTab = 'community'

  private matchFilter = 'ALL'

  private selectedLeagueUid = ''

  private teamInfo: any = {}

  private communityPosts: any[] = []

  private matchData: any[] = []

  private guestRecruitments: any[] = []

  private teamLeagues: any[] = []

  private leagueStandings: any[] = []

  private leagueSchedule: any[] = []

  private members: any[] = []

  private sponsorships: any[] = []

  private sponsorshipSummary: any = null

  private ownerSponsorName = ''

  private ownerSponsor: any = null

  private ownerInfoVisible = false

  private isLoading = false

  private showActionModal = false

  private myRole = ''

  private openMenuMatchUid = ''

  private openMenuGuestUid = ''

  // Community state
  private expandedPostUid = ''

  private postComments: Record<string, any[]> = {}

  private commentTexts: Record<string, string> = {}

  private editingCommentUid = ''

  private editingCommentText = ''

  private reportDialogVisible = false

  private reportTarget: { type: ReportTargetType, uid: string, postUid: string } | null = null

  private reportReason = ''

  private reportDetail = ''

  private reportBlockUser = false

  private reportSubmitting = false

  private readonly reportReasons = ['스팸·광고', '욕설·비하·혐오 표현', '음란물·불쾌한 내용', '개인정보 노출', '기타']

  private currentUserUid = ''

  private showWriteModal = false

  private editingPost: any = null

  private writeForm: WriteForm = {
    title: '',
    content: '',
    imagePreview: '',
    imageFileUid: '',
    isNotice: false,
  }

  // Members state
  private memberStats: MemberStats = {
    total: 0,
    male: 0,
    female: 0,
    avgAge: 0,
  }

  // Sponsorship state
  private teamBanners: any[] = []

  private tabs: TabItem[] = [
    { key: 'community', label: '커뮤니티' },
    { key: 'match', label: '매치경기' },
    { key: 'league', label: '리그경기' },
    { key: 'members', label: '회원정보' },
    { key: 'sponsorship', label: '광고내역' },
  ]

  // ===== Computed =====
  get defaultLogo(): string {
    return 'https://ui-avatars.com/api/?name=T&background=061da1&color=fff&size=60';
  }

  private resolveLogo(raw: string | null | undefined): string {
    if (!raw) return this.defaultLogo;
    return fileUrl(raw, THUMB.SMALL);
  }

  get defaultAvatar(): string {
    return 'https://ui-avatars.com/api/?name=U&background=ccc&color=fff&size=40';
  }

  get isOwner(): boolean {
    return this.myRole === 'OWNER';
  }

  get myRoleLabel(): string {
    switch (this.myRole) {
      case 'OWNER': return '운영자';
      case 'MANAGER': return '구단주';
      case 'MEMBER': return '구단원';
      default: return '운영자';
    }
  }

  get isMember(): boolean {
    return this.myRole === 'MEMBER' || this.myRole === 'MANAGER';
  }

  get isManager(): boolean {
    return this.myRole === 'MANAGER';
  }

  get filteredMatches(): any[] {
    const list = this.matchFilter === 'ALL'
      ? [...this.matchData]
      : this.matchData.filter((m) => m.matchType === this.matchFilter);
    // 가까운 일정이 위(지난 경기는 그 아래 최근 순) — utils/sortByNearest. matchDate·matchTime은 화면용으로 바꾼 값이라 sortTime을 쓴다
    return list.sort(byNearest((m: any) => m.sortTime));
  }

  get noticePosts(): any[] {
    return this.communityPosts.filter((p) => p.noticeStatus);
  }

  get regularPosts(): any[] {
    return this.communityPosts.filter((p) => !p.noticeStatus);
  }

  get sortedMembers(): any[] {
    const roleOrder: Record<string, number> = {
      OWNER: 0,
      MANAGER: 1,
      MEMBER: 2,
    };
    return [...this.members].sort((a, b) => (roleOrder[a.role] || 2) - (roleOrder[b.role] || 2));
  }

  get sectionStyle(): Record<string, string> {
    if (this.sectionTop !== null) {
      return {
        top: `${this.sectionTop}px`,
        transition: this.isDragging ? 'none' : 'top 0.3s ease',
      };
    }
    return {};
  }

  // ===== Lifecycle =====
  /** 창이 펼쳐져 있을 때만 문서 전체 클릭을 듣는다 — 창 위 빈 곳은 레이아웃의 헤더라 이 페이지의 @click이 닿지 않는다(2026-12) */
  @Watch('isExpanded')
  onSectionExpandedChanged(expanded: boolean): void {
    document.removeEventListener('click', this.onOutsideTap);
    if (!expanded) return;
    // 펼친 그 클릭이 곧바로 닫기로 잡히지 않게 다음 틱에 붙인다
    setTimeout(() => {
      if (!this.isExpanded) return;
      document.addEventListener('click', this.onOutsideTap);
      this.$once('hook:beforeDestroy', () => document.removeEventListener('click', this.onOutsideTap));
    }, 0);
  }

  async created() {
    const teamCode = this.$route.params.teamCode
      || this.$route.query.teamCode as string || '';
    if (teamCode) {
      try {
        const res = await getTeamByCode(teamCode);
        if (res.data && res.data.uid) {
          this.teamUid = res.data.uid;
        }
      } catch (e) {
        console.error('팀 코드로 조회 실패:', e);
        this.$message.error('존재하지 않는 팀입니다.');
        this.$router.replace('/');
        return;
      }
    } else if (this.$route.query.teamUid) {
      // /team?teamUid=... (팀원 상세 등에서 이동) — 예전엔 무시하고 내 팀을 보여줬다
      this.teamUid = this.$route.query.teamUid as string;
    } else {
      try {
        const res = await getMyTeams();
        if (res.data && res.data.uid) {
          this.teamUid = res.data.uid;
        }
      } catch (e) {
        console.warn('내 팀 조회 실패:', e);
      }
    }
    const tabQuery = this.$route.query.tab as string | undefined;
    if (tabQuery) {
      this.activeTab = tabQuery;
    }
    if (this.teamUid) {
      await this.loadTeamInfo();
    }
  }

  mounted(): void {
    document.addEventListener('click', this.handleDocumentClickForMenu);
  }

  beforeDestroy(): void {
    document.removeEventListener('click', this.handleDocumentClickForMenu);
  }

  // ===== Watchers =====
  @Watch('activeTab')
  async onTabChange() {
    if (this.$route.query.tab !== this.activeTab) {
      this.$router.replace({
        path: this.$route.path,
        query: { ...this.$route.query, tab: this.activeTab },
      }).catch(() => { /* ignore NavigationDuplicated */ });
    }
    await this.loadTabData();
  }

  @Watch('selectedLeagueUid')
  async onLeagueChange() {
    if (this.selectedLeagueUid) {
      await this.loadLeagueData();
    }
  }

  // ===== Data Loading =====
  private async loadTeamInfo(): Promise<void> {
    this.isLoading = true;
    try {
      const res = await getTeamDetail(this.teamUid);
      this.teamInfo = res.data || {};
      await Promise.all([
        this.loadOwnerSponsor(),
        this.loadMyRole(),
      ]);
      await this.loadTabData();
    } catch (error: any) {
      console.error('팀 정보 로드 실패:', error);
      // 삭제된 팀 등 — 빈 화면으로 두지 않고 이유를 알린다
      this.$message.error(error?.response?.data?.message || '팀 정보를 불러오지 못했습니다.');
    } finally {
      this.isLoading = false;
    }
  }

  private async loadMyRole(): Promise<void> {
    try {
      const userInfoRes = await getUserInfo();
      if (userInfoRes.data?.uid) this.currentUserUid = userInfoRes.data.uid;
    } catch (e) { /* 무시 */ }
    try {
      const statusRes = await checkMembershipStatus();
      const status = statusRes.data;
      if (status && status.hasCreatedTeam) {
        const myTeamsRes = await getMyTeams();
        const myTeam = Array.isArray(myTeamsRes.data)
          ? myTeamsRes.data[0] : myTeamsRes.data;
        if (myTeam && myTeam.uid === this.teamUid) {
          this.myRole = 'OWNER';
          return;
        }
      }
      if (status && status.hasTeam) {
        const myTeamsRes = await getMyTeams();
        const myTeam = Array.isArray(myTeamsRes.data)
          ? myTeamsRes.data[0] : myTeamsRes.data;
        if (myTeam && myTeam.uid === this.teamUid) {
          this.myRole = 'MEMBER';
        }
      }
    } catch (e) {
      console.warn('내 역할 확인 실패:', e);
    }
  }

  private async loadOwnerSponsor(): Promise<void> {
    try {
      const res = await getTeamSponsorships(this.teamUid);
      const list: any[] = res.data || [];
      const owner = list.find((s: any) => s.sponsorshipType === 'OWNER' && s.status === 'ACTIVE');
      if (owner) {
        const ownerSponsors = list.filter((s: any) => s.sponsorUid === owner.sponsorUid && s.status === 'ACTIVE');
        const totalAmount = ownerSponsors.reduce((sum: number, s: any) => sum + (s.amount || 0), 0);
        const joinDate = ownerSponsors
          .map((s: any) => s.createdDate)
          .sort()[0];
        this.ownerSponsor = {
          ...owner,
          totalSponsorAmount: totalAmount,
          sponsorCount: ownerSponsors.length,
          joinDate,
        };
        this.ownerSponsorName = owner.sponsorName || '구단주';
      }
    } catch (e) {
      // 구단주 정보 없을 수 있음
    }
  }

  private async loadTabData(): Promise<void> {
    switch (this.activeTab) {
      case 'community':
        await this.loadCommunityPosts();
        break;
      case 'match':
        await Promise.all([
          this.loadMatchData(),
          this.loadGuestRecruitments(),
        ]);
        break;
      case 'league':
        await this.loadLeagues();
        break;
      case 'members':
        await this.loadMembers();
        break;
      case 'sponsorship':
        await this.loadSponsorships();
        break;
      default:
        break;
    }
  }

  // ===== Community Methods =====
  private async loadCommunityPosts(): Promise<void> {
    try {
      const res = await getTeamPosts(this.teamUid, {
        page: 1,
        size: 50,
      });
      const posts = res.data?.content || res.data || [];
      this.communityPosts = Array.isArray(posts) ? posts : [];
    } catch (error) {
      console.warn('커뮤니티 로드 실패:', error);
      this.communityPosts = [];
    }
  }

  private async togglePostExpand(postUid: string): Promise<void> {
    if (this.expandedPostUid === postUid) {
      this.expandedPostUid = '';
      return;
    }
    this.expandedPostUid = postUid;
    if (!this.commentTexts[postUid]) {
      this.$set(this.commentTexts, postUid, '');
    }
    await this.loadPostComments(postUid);
  }

  // ===== 신고·차단 =====
  private openReportDialog(type: ReportTargetType, target: any, postUid = ''): void {
    this.reportTarget = { type, uid: target.uid, postUid };
    this.reportReason = '';
    this.reportDetail = '';
    this.reportBlockUser = false;
    this.reportDialogVisible = true;
  }

  private async submitReport(): Promise<void> {
    if (!this.reportTarget || !this.reportReason) return;
    this.reportSubmitting = true;
    try {
      await reportContent({
        targetType: this.reportTarget.type,
        targetUid: this.reportTarget.uid,
        reason: this.reportReason,
        reasonDetail: this.reportReason === '기타' ? this.reportDetail.trim() : undefined,
        blockUser: this.reportBlockUser,
      });
      this.reportDialogVisible = false;
      this.$message.success('신고가 접수되었습니다. 신고한 글은 더 이상 보이지 않습니다.');
      await this.reloadCommunity(this.reportTarget.postUid);
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '신고에 실패했습니다.');
    } finally {
      this.reportSubmitting = false;
    }
  }

  private async confirmBlockUser(userUid: string, writer: string): Promise<void> {
    if (!userUid) return;
    try {
      await this.$confirm(
        `${writer || '이 사용자'}님을 차단하시겠습니까?\n차단하면 이 사용자의 글과 댓글이 보이지 않습니다. 차단 해제는 마이페이지에서 할 수 있습니다.`,
        '사용자 차단',
        { confirmButtonText: '차단', cancelButtonText: '취소', type: 'warning' },
      );
    } catch (e) {
      return;
    }
    try {
      await blockUser(userUid);
      this.$message.success('차단했습니다.');
      await this.reloadCommunity(this.expandedPostUid);
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '차단에 실패했습니다.');
    }
  }

  /** 신고·차단 후 숨겨진 글/댓글이 바로 빠지도록 목록과 펼친 댓글을 다시 불러옴 */
  private async reloadCommunity(postUid: string): Promise<void> {
    await this.loadCommunityPosts();
    if (postUid && this.communityPosts.some((p) => p.uid === postUid)) {
      await this.loadPostComments(postUid);
    } else if (postUid === this.expandedPostUid) {
      this.expandedPostUid = '';
    }
  }

  private async loadPostComments(postUid: string): Promise<void> {
    try {
      const res = await getComments(postUid);
      const comments = res.data?.content || res.data || [];
      const list = Array.isArray(comments) ? comments : [];
      if (this.currentUserUid) {
        list.forEach((c: any) => { c.isMine = c.userUid === this.currentUserUid; });
      }
      this.$set(this.postComments, postUid, list);
    } catch (e) {
      this.$set(this.postComments, postUid, []);
    }
  }

  private async toggleLike(post: any): Promise<void> {
    if (!this.isMember && !this.isOwner) {
      this.$message.warning('팀 회원만 좋아요를 누를 수 있습니다.');
      return;
    }
    try {
      await likeTeamPost(post.uid);
      if (post.likeStatus) {
        post.likeCount = (post.likeCount || 1) - 1;
        post.likeStatus = false;
      } else {
        post.likeCount = (post.likeCount || 0) + 1;
        post.likeStatus = true;
      }
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '좋아요 처리에 실패했습니다.');
    }
  }

  // 연타 방지(2026-12-04) — 진행 중에 다시 누르면 무시. 예전엔 빠르게 두 번 누르면 같은 요청이 두 번 나갔다
  private submitCommentBusy = false;

  private async submitComment(postUid: string): Promise<void> {
    if (this.submitCommentBusy) return;
    this.submitCommentBusy = true;
    try {
      await this.submitCommentOnce(postUid);
    } finally {
      this.submitCommentBusy = false;
    }
  }

  private async submitCommentOnce(postUid: string): Promise<void> {
    if (!this.isMember && !this.isOwner) {
      this.$message.warning('팀 회원만 댓글을 작성할 수 있습니다.');
      return;
    }
    const text = this.commentTexts[postUid];
    if (!text || !text.trim()) return;
    try {
      await addComment({
        postUid,
        contents: text.trim(),
      });
      this.$set(this.commentTexts, postUid, '');
      await this.loadPostComments(postUid);
      // 댓글 카운트 업데이트
      const post = this.communityPosts.find((p) => p.uid === postUid);
      if (post) {
        post.commentCount = (post.commentCount || 0) + 1;
      }
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '댓글 작성에 실패했습니다.');
    }
  }

  private startEditComment(comment: any): void {
    this.editingCommentUid = comment.uid;
    this.editingCommentText = comment.contents;
  }

  private cancelEditComment(): void {
    this.editingCommentUid = '';
    this.editingCommentText = '';
  }

  private async submitEditComment(comment: any, postUid: string): Promise<void> {
    const text = this.editingCommentText.trim();
    if (!text) return;
    try {
      await updateComment(comment.uid, { contents: text });
      this.cancelEditComment();
      await this.loadPostComments(postUid);
      this.$message.success('댓글이 수정되었습니다.');
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '댓글 수정에 실패했습니다.');
    }
  }

  private async confirmDeleteComment(comment: any, postUid?: string): Promise<void> {
    try {
      await this.$confirm('댓글을 삭제하시겠습니까?', '댓글 삭제', {
        confirmButtonText: '삭제',
        cancelButtonText: '취소',
        type: 'warning',
      });
      await deleteComment(comment.uid);
      const targetPostUid = postUid || this.expandedPostUid;
      if (targetPostUid) {
        await this.loadPostComments(targetPostUid);
        const post = this.communityPosts.find((p) => p.uid === targetPostUid);
        if (post) post.commentCount = Math.max(0, (post.commentCount || 1) - 1);
      }
      this.$message.success('댓글이 삭제되었습니다.');
    } catch (e: any) {
      // 확인 창 취소('cancel'/'close')는 조용히, 삭제 실패는 알린다 — 예전엔 둘 다 무시돼 실패해도 아무 반응이 없었다
      if (e !== 'cancel' && e !== 'close') {
        this.$message.error(e?.response?.data?.message || '댓글 삭제에 실패했습니다.');
      }
    }
  }

  private getPostImage(post: any): string {
    if (post.fileList && post.fileList.length > 0) {
      const file = post.fileList[0];
      // fileList는 문자열(fileUid) 배열로 반환됨
      if (typeof file === 'string' && file) {
        return fileUrl(file, THUMB.MEDIUM);
      }
      if (file.fileUrl) return fileUrl(file.fileUrl, THUMB.MEDIUM);
      if (file.fileUid) {
        return fileUrl(file.fileUid, THUMB.MEDIUM);
      }
    }
    return '';
  }

  private openWriteModal(): void {
    this.editingPost = null;
    this.writeForm = {
      title: '',
      content: '',
      imagePreview: '',
      imageFileUid: '',
      isNotice: false,
    };
    this.showWriteModal = true;
  }

  private editPost(post: any): void {
    this.editingPost = post;
    // fileList는 문자열(fileUid) 배열로 반환됨
    let existingFileUid = '';
    if (post.fileList && post.fileList.length > 0) {
      const file = post.fileList[0];
      existingFileUid = typeof file === 'string' ? file : (file.fileUid || '');
    }
    this.writeForm = {
      title: post.title || '',
      content: post.content || '',
      imagePreview: this.getPostImage(post),
      imageFileUid: existingFileUid,
      isNotice: post.noticeStatus || false,
    };
    this.showWriteModal = true;
  }

  private closeWriteModal(): void {
    this.showWriteModal = false;
    this.editingPost = null;
  }

  private async handleImageUpload(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    if (!input.files || input.files.length === 0) return;
    const file = input.files[0];
    // 미리보기
    const reader = new FileReader();
    reader.onload = (e) => {
      this.writeForm.imagePreview = (e.target?.result as string) || '';
    };
    reader.readAsDataURL(file);
    // 파일 업로드
    try {
      const formData = new FormData();
      formData.append('file', file);
      const res = await uploadFile('/attached-file', formData);
      if (res.data && res.data.uid) {
        this.writeForm.imageFileUid = res.data.uid;
      }
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '이미지 업로드에 실패했습니다.');
    }
  }

  private removeImage(): void {
    this.writeForm.imagePreview = '';
    this.writeForm.imageFileUid = '';
  }

  @Watch('writeForm.isNotice')
  onNoticeChanged(val: boolean): void {
    if (val) {
      this.writeForm.imagePreview = '';
      this.writeForm.imageFileUid = '';
    }
  }

  // 연타 방지(2026-12-04) — 진행 중에 다시 누르면 무시. 예전엔 빠르게 두 번 누르면 같은 요청이 두 번 나갔다
  private submitWriteFormBusy = false;

  private async submitWriteForm(): Promise<void> {
    if (this.submitWriteFormBusy) return;
    this.submitWriteFormBusy = true;
    try {
      await this.submitWriteFormOnce();
    } finally {
      this.submitWriteFormBusy = false;
    }
  }

  private async submitWriteFormOnce(): Promise<void> {
    if (!this.writeForm.title.trim()) {
      this.$message.warning('제목을 입력하세요.');
      return;
    }
    try {
      const fileList = (this.writeForm.imageFileUid && !this.writeForm.isNotice)
        ? [{ fileUid: this.writeForm.imageFileUid }] : [];
      if (this.editingPost) {
        await updateTeamPost(this.editingPost.uid, {
          title: this.writeForm.title,
          content: this.writeForm.content,
          noticeStatus: this.writeForm.isNotice,
          fileList,
        });
        this.$message.success('게시글이 수정되었습니다.');
      } else {
        await addTeamPost({
          teamUid: this.teamUid,
          title: this.writeForm.title,
          content: this.writeForm.content,
          noticeStatus: this.writeForm.isNotice,
          fileList,
        });
        this.$message.success('게시글이 등록되었습니다.');
      }
      this.closeWriteModal();
      await this.loadCommunityPosts();
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '게시글 처리에 실패했습니다.');
    }
  }

  private async confirmDeletePost(post: any): Promise<void> {
    try {
      await this.$confirm('게시글을 삭제하시겠습니까?', '게시글 삭제', {
        confirmButtonText: '삭제',
        cancelButtonText: '취소',
        type: 'warning',
      });
      await deleteTeamPost(post.uid);
      this.$message.success('게시글이 삭제되었습니다.');
      await this.loadCommunityPosts();
    } catch (e: any) {
      // 확인 창 취소('cancel'/'close')는 조용히, 삭제 실패는 알린다 — 예전엔 둘 다 무시돼 실패해도 아무 반응이 없었다
      if (e !== 'cancel' && e !== 'close') {
        this.$message.error(e?.response?.data?.message || '게시글 삭제에 실패했습니다.');
      }
    }
  }

  // ===== Match Methods =====
  private async loadMatchData(): Promise<void> {
    try {
      const res = await getMyTeamMatches(this.teamUid, {});
      const matches = res.data?.content || res.data || [];
      const dayNames = ['일', '월', '화', '수', '목', '금', '토'];

      this.matchData = matches.map((m: any) => {
        const matchDate = new Date(m.matchDate);
        const maxPlayers = this.getMaxPlayers(m.matchFormat);
        return {
          uid: m.uid,
          matchDate: this.formatMatchDate(m.matchDate),
          matchDay: dayNames[matchDate.getDay()],
          sortTime: matchTimestamp(m.matchDate, m.matchTime),
          matchTime: this.formatAmPm(m.matchTime), // 예전엔 'Pm 09:00'·'Pm 19:00'처럼 오전/24시간에도 Pm을 붙였다
          matchType: m.matchType,
          matchFormat: m.matchFormat || '',
          stadiumName: m.stadiumName || '',
          status: m.status,
          homeName: m.hostTeamName || this.teamInfo.name || '',
          homeLogo: m.hostTeamLogoUrl || this.teamInfo.logoUrl || this.defaultLogo,
          homeScore: m.homeScore,
          awayName: m.opponentTeamName || m.guestTeamName || '-',
          awayLogo: m.guestTeamLogoUrl || this.defaultLogo,
          awayScore: m.awayScore,
          maxPlayers: m.maxPlayers || maxPlayers,
          currentPlayers: m.currentPlayers || m.applicationCount || 0,
          teamMemberCount: m.teamMemberCount || 0,
          guestCurrentMembers: m.guestCurrentMembers || 0,
          fee: m.fee || 0,
        };
      });
    } catch (error) {
      console.warn('매치 데이터 로드 실패:', error);
      this.matchData = [];
    }
  }

  private getMaxPlayers(format: string): number {
    const formatMap: Record<string, number> = {
      '4vs4': 8,
      '5vs5': 10,
      '6vs6': 12,
      '7vs7': 14,
      FOUR_VS_FOUR: 8,
      FIVE_VS_FIVE: 10,
      SIX_VS_SIX: 12,
      SEVEN_VS_SEVEN: 14,
    };
    return formatMap[format] || 10;
  }

  private getMatchFormatLabel(format: string): string {
    const labelMap: Record<string, string> = {
      '4vs4': '매치4:4전',
      '5vs5': '매치5:5전',
      '6vs6': '매치6:6전',
      '7vs7': '매치7:7전',
      FOUR_VS_FOUR: '매치4:4전',
      FIVE_VS_FIVE: '매치5:5전',
      SIX_VS_SIX: '매치6:6전',
      SEVEN_VS_SEVEN: '매치7:7전',
    };
    return labelMap[format] || format;
  }

  private goToMatchDetail(match: any): void {
    this.$router.push({
      path: `/match-detail/${match.uid}`,
      query: { type: 'match' },
    });
  }

  private goToLeagueMatchDetail(lm: any): void {
    this.$router.push({
      path: `/match-detail/${lm.uid}`,
      query: {
        type: 'league',
        leagueUid: lm.leagueUid || this.selectedLeagueUid,
      },
    });
  }

  private toggleMatchMenu(uid: string): void {
    this.openMenuMatchUid = this.openMenuMatchUid === uid ? '' : uid;
  }

  private handleDocumentClickForMenu(): void {
    if (this.openMenuMatchUid) this.openMenuMatchUid = '';
    // 게스트 모집 메뉴도 바깥을 누르면 닫는다 — 예전엔 매치 메뉴만 닫혀 게스트 메뉴가 열린 채 남았다
    if (this.openMenuGuestUid) this.openMenuGuestUid = '';
  }

  private async handleMatchMenuCommand(command: string, match: any): Promise<void> {
    this.openMenuMatchUid = '';
    if (command === 'edit') {
      this.$router.push({
        path: '/match-create',
        query: { matchUid: match.uid, teamUid: match.hostTeamUid },
      });
    } else if (command === 'delete') {
      try {
        await this.$confirm(
          '매치를 삭제하면 참가한 모든 팀과 게스트에게 참가비가 전액 환불됩니다. 삭제하시겠습니까?',
          '매치 삭제',
          { confirmButtonText: '삭제', cancelButtonText: '취소', type: 'warning' },
        );
      } catch {
        return;
      }
      try {
        await deleteMatch(match.uid);
        this.$message.success('매치가 삭제되었습니다.');
        await this.loadMatchData();
      } catch (e: any) {
        this.$message.error(e?.response?.data?.message || '삭제 중 오류가 발생했습니다.');
      }
    }
  }

  // ===== Guest Recruitment Methods =====
  private async loadGuestRecruitments(): Promise<void> {
    try {
      const res = await getTeamRecruitments(this.teamUid);
      const recruitments = res.data || [];
      this.guestRecruitments = Array.isArray(recruitments)
        ? recruitments.sort((a: any, b: any) => {
          const dateA = new Date(a.matchDate).getTime();
          const dateB = new Date(b.matchDate).getTime();
          return dateA - dateB;
        })
        : [];
    } catch (error) {
      console.warn('게스트 모집 데이터 로드 실패:', error);
      this.guestRecruitments = [];
    }
  }

  private toggleGuestMenu(uid: string): void {
    this.openMenuGuestUid = this.openMenuGuestUid === uid ? '' : uid;
  }

  private async handleGuestMenuCommand(command: string, recruitment: any): Promise<void> {
    this.openMenuGuestUid = '';
    if (command === 'delete') {
      try {
        await this.$confirm(
          '게스트 모집을 취소하시겠습니까? 승인된 게스트에게 알림이 발송됩니다.',
          '게스트 모집 취소',
          { confirmButtonText: '모집취소', cancelButtonText: '돌아가기', type: 'warning' },
        );
      } catch {
        return;
      }
      try {
        await cancelGuestRecruitment(recruitment.uid);
        this.$message.success('게스트 모집이 취소되었습니다.');
        await this.loadGuestRecruitments();
      } catch (e: any) {
        this.$message.error(e?.response?.data?.message || '취소 중 오류가 발생했습니다.');
      }
    }
  }

  private getGuestStatusLabel(status: string): string {
    const statusMap: Record<string, string> = {
      RECRUITING: '모집중',
      COMPLETED: '완료',
      CANCELLED: '취소됨',
      EXPIRED: '마감',
    };
    return statusMap[status] || status;
  }

  private getGuestStatusClass(status: string): string {
    const classMap: Record<string, string> = {
      RECRUITING: 'recruiting',
      COMPLETED: 'completed',
      CANCELLED: 'cancelled',
      EXPIRED: 'expired',
    };
    return classMap[status] || '';
  }

  private getPositionLabel(position: string): string {
    const positionMap: Record<string, string> = {
      FIELD: '필드',
      GK: '골키퍼',
      ANY: '전체',
    };
    return positionMap[position] || position;
  }

  private formatGuestDate(dateStr: string): string {
    if (!dateStr) return '';
    const date = new Date(dateStr);
    const dayNames = ['일', '월', '화', '수', '목', '금', '토'];
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    const dayName = dayNames[date.getDay()];
    return `${month}월 ${day}일(${dayName})`;
  }

  // ===== League Methods =====
  private async loadLeagues(): Promise<void> {
    try {
      const res = await getLeaguesByTeam(this.teamUid);
      this.teamLeagues = res.data || [];
      if (this.teamLeagues.length > 0 && !this.selectedLeagueUid) {
        this.selectedLeagueUid = this.teamLeagues[0].uid;
        await this.loadLeagueData();
      }
    } catch (error) {
      console.warn('리그 정보 로드 실패:', error);
      this.teamLeagues = [];
    }
  }

  private async loadLeagueData(): Promise<void> {
    if (!this.selectedLeagueUid) return;
    try {
      const [standingsRes, scheduleRes] = await Promise.all([
        getLeagueStandings(this.selectedLeagueUid),
        getLeagueAllMatches(this.selectedLeagueUid),
      ]);
      this.leagueStandings = standingsRes.data || [];
      const schedule = scheduleRes.data || [];
      // 이 팀의 경기만 — 가까운 일정이 위
      this.leagueSchedule = schedule
        .filter((m: any) => m.homeTeamUid === this.teamUid || m.awayTeamUid === this.teamUid)
        .sort(byNearest((m: any) => matchTimestamp(m.matchDate, m.matchTime)));
    } catch (error) {
      console.warn('리그 데이터 로드 실패:', error);
    }
  }

  private get returnTeamCode(): string {
    return (this.$route.params.teamCode as string) || '';
  }

  private goToLeagueSchedule(): void {
    this.$router.push({
      path: '/league-schedule',
      query: {
        leagueUid: this.selectedLeagueUid,
        returnTeamCode: this.returnTeamCode,
      },
    });
  }

  private goToLeagueStatus(): void {
    this.$router.push({
      path: '/league-status',
      query: {
        leagueUid: this.selectedLeagueUid,
        returnTeamCode: this.returnTeamCode,
      },
    });
  }

  private goToTeamLeagueStatus(): void {
    this.$router.push({
      path: '/league-status',
      query: {
        leagueUid: this.selectedLeagueUid,
        teamUid: this.teamUid,
        returnTeamCode: this.returnTeamCode,
      },
    });
  }

  // ===== Members Methods =====
  private async loadMembers(): Promise<void> {
    try {
      const res = await getTeamMembers(this.teamUid);
      this.members = res.data || [];
      this.computeMemberStats();
    } catch (error) {
      console.warn('회원 정보 로드 실패:', error);
      this.members = [];
    }
  }

  private computeMemberStats(): void {
    const total = this.members.length;
    let male = 0;
    let female = 0;
    let totalAge = 0;
    let ageCount = 0;
    const today = new Date();

    this.members.forEach((m: any) => {
      if (m.gender === 0 || m.userGender === 0) male += 1;
      else if (m.gender === 1 || m.userGender === 1) female += 1;

      const birth = m.birth || m.userBirth;
      if (birth) {
        // 회원 상세와 같은 방식(만 나이)으로 계산
        const b = new Date(birth);
        let age = today.getFullYear() - b.getFullYear();
        const monthDiff = today.getMonth() - b.getMonth();
        if (monthDiff < 0 || (monthDiff === 0 && today.getDate() < b.getDate())) age -= 1;
        if (age > 0 && age < 100) {
          totalAge += age;
          ageCount += 1;
        }
      }
    });

    this.memberStats = {
      total,
      male,
      female,
      avgAge: ageCount > 0 ? Math.round(totalAge / ageCount) : 0,
    };
  }

  private goToMemberDetail(member: any): void {
    this.$router.push({
      path: `/member-detail/${member.uid}`,
      query: { teamUid: this.teamUid },
    });
  }

  // ===== Sponsorship Methods =====
  private async loadSponsorships(): Promise<void> {
    try {
      const [spRes, bannerRes] = await Promise.all([
        getTeamSponsorships(this.teamUid),
        getTeamBanners(this.teamUid),
      ]);
      this.sponsorships = spRes.data || [];
      this.teamBanners = bannerRes.data || [];
    } catch (error) {
      console.warn('광고 내역 로드 실패:', error);
      this.sponsorships = [];
    }
  }

  private getSponsorTypeLabel(type: string): string {
    const typeMap: Record<string, string> = {
      OWNER: '구단주',
      REGULAR: '정기',
      ONE_TIME: '1회',
    };
    return typeMap[type] || '광고';
  }

  private getSponsorRoleBadgeClass(type: string): string {
    const classMap: Record<string, string> = {
      OWNER: 'badge-owner',
      REGULAR: 'badge-regular',
      ONE_TIME: 'badge-onetime',
    };
    return classMap[type] || 'badge-onetime';
  }

  private goToSponsorDetail(sp: any): void {
    const memberUid = sp.sponsorMemberUid || sp.sponsorUid;
    if (memberUid) {
      this.$router.push({
        path: `/member-detail/${memberUid}`,
        query: { teamUid: this.teamUid },
      });
    }
  }

  private formatDate(dateStr: string): string {
    return this.formatDateTime(dateStr);
  }

  // ===== Navigation =====
  private goToDashboard(): void {
    this.$router.push({
      path: '/team-dashboard',
      query: { teamUid: this.teamUid },
    });
  }

  private goToTeamSettings(): void {
    this.$router.push({
      path: '/team-settings',
      query: { teamUid: this.teamUid },
    });
  }

  private showOwnerInfo(): void {
    this.ownerInfoVisible = true;
  }

  private handleAction(action: string): void {
    this.showActionModal = false;
    switch (action) {
      case 'match':
        this.$router.push({
          path: '/match-create',
          query: { teamUid: this.teamUid },
        });
        break;
      case 'guest':
        this.$router.push({
          path: '/guest-recruit',
          query: { teamUid: this.teamUid },
        });
        break;
      case 'recruit':
        if (this.teamInfo && this.teamInfo.recruitingMembers) {
          this.handleStopRecruitment();
        } else {
          this.$router.push({
            path: '/recruitment-create',
            query: { teamUid: this.teamUid },
          });
        }
        break;
      case 'invite':
        this.copyInviteLink();
        break;
      default:
        break;
    }
  }

  private async handleStopRecruitment(): Promise<void> {
    try {
      await this.$confirm('회원 모집을 종료하시겠습니까?', '모집 종료', {
        confirmButtonText: '종료',
        cancelButtonText: '취소',
        type: 'warning',
      });
    } catch (e) {
      return;
    }
    try {
      await stopRecruitment(this.teamUid);
      this.teamInfo.recruitingMembers = false;
      this.$message.success('회원 모집이 종료되었습니다.');
    } catch (e) {
      this.$message.error(e?.response?.data?.message || '모집 종료에 실패했습니다.');
    }
  }

  private copyInviteLink(): void {
    const inviteCode = this.teamInfo.inviteCode || this.teamInfo.teamCode;
    if (!inviteCode) {
      this.$message.error('초대 코드를 찾을 수 없습니다.');
      return;
    }
    const link = `${window.location.origin}/team-recruit-detail/${this.teamUid}?code=${inviteCode}`;
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(link).then(() => {
        this.$message.success('초대 링크가 복사되었습니다!');
      }).catch(() => {
        this.fallbackCopyText(link);
      });
    } else {
      this.fallbackCopyText(link);
    }
  }

  private fallbackCopyText(text: string): void {
    const textarea = document.createElement('textarea');
    textarea.value = text;
    textarea.style.position = 'fixed';
    textarea.style.opacity = '0';
    document.body.appendChild(textarea);
    textarea.focus();
    textarea.select();
    try {
      document.execCommand('copy');
      this.$message.success('초대 링크가 복사되었습니다.');
    } catch (e) {
      this.$message.error('링크 복사에 실패했습니다.');
    } finally {
      document.body.removeChild(textarea);
    }
  }

  // ===== Drag Handlers =====
  /** 펼친 창의 빈 곳(창 바깥)을 누르면 닫는다 — 버튼·입력·헤더 아이콘 등 누를 수 있는 곳은 제외(2026-12) */
  private onOutsideTap(e: MouseEvent): void {
    if (!this.isExpanded) return;
    const t = e.target as HTMLElement;
    if (t.closest('.league-section, button, a, input, select, textarea, i, img, svg, .el-select, .el-popover, .el-dialog, .el-message-box, .footer, [role="button"]')) return;
    this.collapseSection();
  }

  private collapseSection(): void {
    this.sectionTop = this.collapsedTop;
    this.isExpanded = false;
  }

  private expandSection(): void {
    this.sectionTop = this.expandedTop;
    this.isExpanded = true;
  }

  private onDragStart(e: TouchEvent | MouseEvent): void {
    this.fromHandle = !!(e.target as HTMLElement).closest('.league-section-handle');
    this.isDragging = true;
    this.dragStartY = 'touches' in e ? e.touches[0].clientY : e.clientY;
    const el = (e.target as HTMLElement).closest('.league-section') as HTMLElement;
    if (el) {
      this.dragStartTop = el.getBoundingClientRect().top;
    }
    this.dragStartSectionTop = this.sectionTop;
    if (this.fromHandle) {
      document.addEventListener('touchmove', this.onDragMove, { passive: false });
    } else {
      document.addEventListener('touchmove', this.onDragMove);
    }
    document.addEventListener('mousemove', this.onDragMove);
    document.addEventListener('touchend', this.onDragEnd);
    document.addEventListener('mouseup', this.onDragEnd);
  }

  private onDragMove(e: TouchEvent | MouseEvent): void {
    if (!this.isDragging) return;
    if (this.fromHandle && 'cancelable' in e && e.cancelable) e.preventDefault();
    const clientY = 'touches' in e
      ? (e as TouchEvent).touches[0].clientY : (e as MouseEvent).clientY;
    const delta = clientY - this.dragStartY;
    let newTop = this.dragStartTop + delta;
    newTop = Math.max(this.expandedTop, Math.min(newTop, this.collapsedTop));
    this.sectionTop = newTop;
  }

  private onDragEnd(): void {
    this.isDragging = false;
    document.removeEventListener('touchmove', this.onDragMove);
    document.removeEventListener('mousemove', this.onDragMove);
    document.removeEventListener('touchend', this.onDragEnd);
    document.removeEventListener('mouseup', this.onDragEnd);
    // 손잡이를 끌지 않고 누르기만 하면 열고 닫기(2026-12)
    const moved = this.sectionTop === null || this.dragStartSectionTop === null
      ? this.sectionTop !== this.dragStartSectionTop
      : Math.abs(this.sectionTop - this.dragStartSectionTop) >= 6;
    if (this.fromHandle && !moved) {
      if (this.isExpanded) this.collapseSection();
      else this.expandSection();
      return;
    }
    if (this.sectionTop === null) return;
    const mid = (this.collapsedTop + this.expandedTop) / 2;
    if (this.sectionTop < mid) {
      this.sectionTop = this.expandedTop;
      this.isExpanded = true;
    } else {
      this.sectionTop = this.collapsedTop;
      this.isExpanded = false;
    }
  }

  // ===== Formatters =====
  private formatMatchDate(dateStr: string): string {
    if (!dateStr) return '';
    const date = new Date(dateStr);
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${month}월 ${day}일`;
  }

  private formatLeagueMatchDate(dateStr: string): string {
    if (!dateStr) return '';
    const date = new Date(dateStr);
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    const dayNames = ['일요일', '월요일', '화요일', '수요일', '목요일', '금요일', '토요일'];
    const dayName = dayNames[date.getDay()];
    return `${month}월 ${day}일 (${dayName})`;
  }

  private formatAmPm(time: string): string {
    const hm = this.formatTime(time);
    const [h, m] = hm.split(':');
    const hour = parseInt(h, 10);
    if (Number.isNaN(hour) || m === undefined) return hm;
    const displayHour = hour > 12 ? hour - 12 : hour;
    return `${hour < 12 ? 'Am' : 'Pm'} ${String(displayHour).padStart(2, '0')}:${m}`;
  }

  private formatTime(time: string): string {
    if (!time) return '';
    const parts = time.split(':');
    if (parts.length < 2) return time;
    return `${parts[0]}:${parts[1]}`;
  }

  private formatDateTime(dateStr: string): string {
    if (!dateStr) return '';
    const date = new Date(dateStr);
    const y = date.getFullYear();
    const m = String(date.getMonth() + 1).padStart(2, '0');
    const d = String(date.getDate()).padStart(2, '0');
    const hh = String(date.getHours()).padStart(2, '0');
    const mm = String(date.getMinutes()).padStart(2, '0');
    return `${y}.${m}.${d} ${hh}:${mm}`;
  }

  private formatAmount(amount: number | null | undefined): string {
    if (!amount) return '0원';
    return `${amount.toLocaleString()}원`;
  }
}
</script>

<style scoped>
.notice-actions {
  margin-top: 8px;
  justify-content: flex-end;
}

.report-guide {
  margin: 0 0 12px;
  font-size: 16px;
  color: #666;
  line-height: 1.5;
}

.report-reasons {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-bottom: 12px;
}

.report-block-check {
  margin-top: 12px;
  white-space: normal;
}

.report-block-check ::v-deep .el-checkbox__label {
  white-space: normal;
  line-height: 1.4;
}

/* ===== Team Profile Section ===== */
.team-profile-section {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 10px 16px 0;
  text-align: center;
}

.team-profile-logo-wrap {
  width: 80px;
  height: 80px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.2);
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 10px;
  border: 3px solid rgba(255, 255, 255, 0.4);
  overflow: hidden;
}

.team-profile-logo {
  width: 100%;
  height: 100%;
  border-radius: 50%;
  object-fit: cover;
}

.team-profile-name {
  color: #fff;
  font-size: 22px;
  font-weight: 800;
  margin: 0 0 2px;
  letter-spacing: -0.3px;
}

.team-profile-owner {
  color: rgba(255, 255, 255, 0.85);
  font-size: 16px;
  margin: 0 0 14px;
  font-weight: 400;
}

.team-profile-buttons {
  display: flex;
  gap: 10px;
}

.team-btn {
  padding: 8px 20px;
  border-radius: 20px;
  font-size: 16px;
  font-weight: 700;
  cursor: pointer;
  border: none;
  transition: all 0.2s ease;
  letter-spacing: -0.2px;
}

.team-btn-outline {
  background: #fff;
  color: #333;
  border: 1.5px solid #fff;
}

.team-btn-outline:active {
  background: #f0f0f0;
}

.team-btn-primary {
  background: #f7c600;
  color: #fff;
  border: 1.5px solid #f7c600;
}

.team-btn-primary:active {
  background: #e0b400;
}

/* ===== Owner Bar ===== */
.team-owner-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin: 0 16px;
  padding: 12px 14px;
  border-bottom: 1px solid #eee;
}

.owner-bar-text {
  color: #333;
  font-size: 16px;
  font-weight: 500;
}

.owner-bar-link {
  color: #f7c600;
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
  padding: 4px 10px;
  background: #fff8e1;
  border-radius: 12px;
}

.owner-bar-link:active {
  opacity: 0.7;
}

/* ===== Tab Nav ===== */
.team-tab-nav {
  display: flex;
  border-bottom: 1px solid #eee;
  padding: 0 16px;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
  scrollbar-width: none;
}

.team-tab-nav::-webkit-scrollbar {
  display: none;
}

.team-tab-item {
  flex-shrink: 0;
  padding: 12px 14px;
  font-size: 17px;
  color: #999;
  cursor: pointer;
  border-bottom: 2px solid transparent;
  transition: all 0.2s ease;
  white-space: nowrap;
}

.team-tab-item.active {
  color: #061da1;
  font-weight: 700;
  border-bottom-color: #061da1;
}

/* ===== Tab Content Container ===== */
.team-tab-content {
  padding: 16px;
}

/* ===== Empty State ===== */
.empty-state {
  text-align: center;
  padding: 60px 20px;
  color: #bbb;
}

.empty-state i {
  font-size: 40px;
  margin-bottom: 12px;
  display: block;
}

.empty-state p {
  font-size: 17px;
  margin: 0;
}

/* ========================================
   커뮤니티 Tab
   ======================================== */

/* 공지사항 카드 */
.notice-card {
  background: #fff;
  border-left: 4px solid #061da1;
  border-radius: 8px;
  padding: 14px 16px;
  margin-bottom: 16px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.notice-card-header {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 8px;
}

.notice-icon {
  font-size: 19px;
}

.notice-title {
  font-size: 17px;
  font-weight: 700;
  color: #333;
}

.notice-content {
  cursor: pointer;
  text-align: left;
}

.notice-text {
  font-size: 16px;
  font-weight: 600;
  color: #333;
  margin: 0 0 2px;
  line-height: 1.5;
  text-align: left;
}

.notice-desc {
  font-size: 15px;
  color: #666;
  margin: 4px 0 0;
  line-height: 1.6;
  text-align: left;
  white-space: pre-line;
}

/* 게시글 피드 */
.community-feed {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.community-post-card {
  background: #fff;
  border-radius: 12px;
  border: 1px solid #f0f0f0;
  overflow: hidden;
  transition: box-shadow 0.2s ease;
}

.community-post-card.expanded {
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.08);
}

.post-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 14px 16px 0;
  cursor: pointer;
}

.post-writer-info {
  display: flex;
  align-items: center;
  gap: 6px;
}

.post-writer-dot {
  color: #4CAF50;
  font-size: 15px;
}

.post-writer-name {
  font-size: 17px;
  font-weight: 600;
  color: #333;
}

.post-date {
  font-size: 15px;
  color: #bbb;
}

.post-body {
  padding: 8px 16px;
  cursor: pointer;
}

.post-content-text {
  font-size: 17px;
  color: #333;
  font-weight: 500;
  margin: 0 0 4px;
  line-height: 1.5;
  text-align: left;
}

.post-content-desc {
  font-size: 16px;
  color: #666;
  margin: 0 0 10px;
  line-height: 1.5;
  text-align: left;
}

.post-image-wrap {
  border-radius: 10px;
  overflow: hidden;
  margin-top: 8px;
}

.post-image {
  width: 100%;
  max-height: 300px;
  object-fit: cover;
  display: block;
}

.post-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 16px 14px;
}

.post-reactions {
  display: flex;
  gap: 16px;
}

.reaction-item {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 16px;
  color: #999;
  cursor: pointer;
}

.reaction-item.like-btn:active {
  transform: scale(0.95);
}

.reaction-item.liked {
  color: #ff4757;
}

.reaction-item.liked i {
  color: #ff4757;
}

.post-actions {
  display: flex;
  gap: 10px;
}

.post-action-btn {
  font-size: 15px;
  color: #999;
  cursor: pointer;
  padding: 2px 6px;
}

.post-action-btn:active {
  color: #666;
}

.post-action-btn.delete {
  color: #ff4757;
}

/* 댓글 영역 */
.post-comments-section {
  border-top: 1px solid #f0f0f0;
  padding: 0 16px 14px;
}

.comments-divider {
  height: 1px;
  background: #f0f0f0;
  margin: 0 -16px 12px;
}

.comments-list {
  margin-bottom: 12px;
}

.comment-item {
  padding: 8px 0;
  border-bottom: 1px solid #f8f8f8;
  position: relative;
}

.comment-item:last-child {
  border-bottom: none;
}

.comment-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}

.comment-writer {
  font-size: 16px;
  font-weight: 600;
  color: #333;
}

.comment-date {
  font-size: 15px;
  color: #bbb;
}

.comment-text {
  text-align: left;
  padding:8px 20px 0;
  font-size: 16px;
  color: #555;
  margin: 0;
  line-height: 1.4;
}

.comment-actions {
  margin-left: auto;
  display: flex;
  gap: 6px;
}

.comment-action-btn {
  font-size: 15px;
  color: #999;
  cursor: pointer;

  &.delete {
    color: #ff4757;
  }

  &:hover {
    opacity: 0.7;
  }
}

.comment-edit-input {
  width: 100%;
  margin-top: 6px;
  padding: 6px 8px;
  font-size: 16px;
  border: 1px solid #ddd;
  border-radius: 6px;
  resize: none;
  min-height: 60px;
  box-sizing: border-box;
  outline: none;

  &:focus {
    border-color: #409eff;
  }
}

.comment-edit-actions {
  display: flex;
  gap: 6px;
  margin-top: 6px;
  justify-content: flex-end;
}

.comment-edit-confirm {
  padding: 4px 12px;
  font-size: 15px;
  background: #409eff;
  color: #fff;
  border: none;
  border-radius: 4px;
  cursor: pointer;
}

.comment-edit-cancel {
  padding: 4px 12px;
  font-size: 15px;
  background: #f0f0f0;
  color: #666;
  border: none;
  border-radius: 4px;
  cursor: pointer;
}

.no-comments {
  text-align: center;
  padding: 16px 0;
  color: #ccc;
  font-size: 16px;
}

.comment-input-row {
  display: flex;
  gap: 8px;
  margin-top: 8px;
}

.comment-input {
  flex: 1;
  padding: 10px 14px;
  border: 1px solid #e0e0e0;
  border-radius: 20px;
  font-size: 16px;
  outline: none;
  transition: border-color 0.2s;
}

.comment-input:focus {
  border-color: #061da1;
}

.comment-submit-btn {
  padding: 8px 16px;
  border: none;
  border-radius: 20px;
  background: #061da1;
  color: #fff;
  font-size: 16px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}

.comment-submit-btn:disabled {
  background: #ccc;
  cursor: not-allowed;
}

/* 글쓰기 버튼 */
.community-write-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  margin-top: 16px;
  margin-bottom:30px;
  padding: 12px;
  background: #f5f7ff;
  border: 1px dashed #061da1;
  border-radius: 10px;
  color: #061da1;
  font-size: 17px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.2s;
}

.community-write-btn:active {
  background: #e8ecff;
}

/* slide-fade transition */
.slide-fade-enter-active {
  transition: all 0.3s ease;
}

.slide-fade-leave-active {
  transition: all 0.2s ease;
}

.slide-fade-enter,
.slide-fade-leave-to {
  opacity: 0;
  transform: translateY(-10px);
}

/* ========================================
   매치경기 Tab
   ======================================== */
.match-filter-row {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
}

.match-filter-tag {
  padding: 6px 14px;
  border-radius: 20px;
  font-size: 16px;
  color: #666;
  background: #f5f5f5;
  cursor: pointer;
  transition: all 0.2s ease;
}

.match-filter-tag.active {
  background: #061da1;
  color: #fff;
}

.match-card-list {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.match-card {
  background: #fff;
  border: 1px solid #eee;
  border-radius: 14px;
  padding: 16px;
  cursor: pointer;
  transition: box-shadow 0.2s;
}

.match-card:active {
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}

.match-card.completed,
.match-card.cancelled {
  opacity: 0.65;
}

.match-card-badges {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}

.match-card-badges .badge-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  min-width: 0;
}

.match-more-btn {
  background: none;
  border: none;
  padding: 4px 6px;
  cursor: pointer;
  color: #aab2cc;
  font-size: 19px;
  border-radius: 6px;
  line-height: 1;
}

.match-more-wrap {
  position: relative;
  flex-shrink: 0;
}

.match-more-menu {
  position: absolute;
  top: 100%;
  right: 0;
  margin: 4px 0 0;
  padding: 6px 0;
  list-style: none;
  background: #fff;
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  box-shadow: 0 2px 12px 0 rgba(0, 0, 0, 0.1);
  min-width: 100px;
  z-index: 2000;
}

.match-more-menu li {
  padding: 8px 16px;
  font-size: 17px;
  color: #606266;
  cursor: pointer;
  white-space: nowrap;
}

.match-more-menu li:hover {
  background: #f5f7fa;
}

.match-more-menu li.danger {
  color: #e53935;
}

.match-more-btn:active {
  background: #f0f2fa;
}

/* ========================================
   게스트 모집 카드
   ======================================== */
.guest-card-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.guest-card {
  background: #fff;
  border: 1px solid #eee;
  border-radius: 14px;
  padding: 16px;
  transition: box-shadow 0.2s;
}

.guest-card:active {
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}

.guest-card.completed {
  opacity: 0.65;
}

.guest-card-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 14px;
}

.guest-card-title-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 1;
}

.guest-card-title {
  font-size: 18px;
  font-weight: 700;
  color: #333;
  margin: 0;
  line-height: 1.4;
}

.guest-status-badge {
  flex-shrink: 0;
  padding: 4px 10px;
  border-radius: 4px;
  font-size: 15px;
  font-weight: 700;
  white-space: nowrap;
}

.guest-status-badge.recruiting {
  background: #e8f5e9;
  color: #4CAF50;
}

.guest-status-badge.completed {
  background: #e3f2fd;
  color: #1976d2;
}

.guest-status-badge.cancelled {
  background: #fce4ec;
  color: #c2185b;
}

.guest-status-badge.expired {
  background: #f3e5f5;
  color: #7b1fa2;
}

.guest-more-wrap {
  position: relative;
  flex-shrink: 0;
}

.guest-more-btn {
  background: none;
  border: none;
  padding: 4px 6px;
  cursor: pointer;
  color: #aab2cc;
  font-size: 19px;
  border-radius: 6px;
  line-height: 1;
}

.guest-more-btn:active {
  background: #f0f2fa;
}

.guest-more-menu {
  position: absolute;
  top: 100%;
  right: 0;
  margin: 4px 0 0;
  padding: 6px 0;
  list-style: none;
  background: #fff;
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  box-shadow: 0 2px 12px 0 rgba(0, 0, 0, 0.1);
  min-width: 100px;
  z-index: 2000;
}

.guest-more-menu li {
  padding: 8px 16px;
  font-size: 17px;
  color: #606266;
  cursor: pointer;
  white-space: nowrap;
}

.guest-more-menu li:hover {
  background: #f5f7fa;
}

.guest-more-menu li.danger {
  color: #e53935;
}

.guest-card-info {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.guest-info-row {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 16px;
}

.guest-info-label {
  min-width: 50px;
  color: #999;
  font-weight: 500;
}

.guest-info-value {
  color: #333;
  font-weight: 600;
  flex: 1;
}

.guest-recruit-status {
  color: #4CAF50;
}

.match-badge {
  padding: 3px 10px;
  border-radius: 4px;
  font-size: 15px;
  font-weight: 700;
}

.match-badge.format-badge {
  background: #8B4513;
  color: #fff;
}

.match-badge.type-badge.friendly {
  background: #4CAF50;
  color: #fff;
}

.match-badge.type-badge.free {
  background: #2196F3;
  color: #fff;
}

.match-badge.status-badge.cancelled {
  background: #fce4ec;
  color: #c2185b;
}

.match-badge.size-badge {
  background: #3F51B5;
  color: #fff;
}

.match-card-datetime {
  font-size: 18px;
  text-align: left;
  font-weight: 700;
  color: #333;
  margin-bottom: 6px;
}

.match-card-bottom {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.match-card-venue {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 16px;
  color: #4CAF50;
  font-weight: 600;
  cursor: pointer;
  min-width: 0;
}

.match-card-venue i {
  font-size: 15px;
}

.match-card-right {
  display: flex;
  /* flex-direction: column; */
  align-items: flex-end;
  gap: 4px;
  flex-shrink: 0;
}

.match-fee-tag {
  font-size: 15px;
  font-weight: 700;
  padding: 2px 8px;
  border-radius: 10px;
}

.match-fee-tag.free {
  background: #e8f5e9;
  color: #4CAF50;
}

.match-fee-tag.paid {
  background: #fff3e0;
  color: #f08717;
}

.match-card-recruit {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.recruit-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #4CAF50;
}

.recruit-count {
  font-size: 16px;
  font-weight: 700;
  color: #4CAF50;
}

/* ========================================
   리그경기 Tab
   ======================================== */
.league-selector-row {
  margin-bottom: 16px;
}

.league-standings {
  margin-bottom: 16px;
}

.standings-table {
  overflow-x: auto;
}

.standings-table table {
  width: 100%;
  border-collapse: collapse;
  font-size: 15px;
}

.standings-table th {
  background: #f8f9fa;
  color: #666;
  font-weight: 600;
  padding: 8px 4px;
  text-align: center;
  white-space: nowrap;
  border-bottom: 2px solid #e0e0e0;
}

.standings-table td {
  padding: 10px 4px;
  text-align: center;
  /* border-bottom: 1px solid #f0f0f0; */
  color: #333;
  font-size: 15px;
}

.standings-table .rank-th {
  width: 30px;
}

.standings-table .team-th {
  text-align: left;
  min-width: 80px;
}

.standings-table .rank-cell {
  font-weight: 700;
  color: #333;
  font-size: 17px;
}

.standings-table .team-name-cell {
  text-align: left;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 6px;
}

.standings-team-logo {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  object-fit: cover;
}

.standings-table .points-cell {
  font-weight: 700;
  color: #f08717;
}

.my-team-row {
  background: #061da1 !important;
}

.my-team-row td {
  color: #fff !important;
  font-weight: 600;
}

.my-team-row .rank-cell {
  color: #fff !important;
}

.my-team-row .points-cell {
  color: #ffd700 !important;
}

/* 리그 액션 버튼 */
.league-action-buttons {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 20px;
  flex-wrap: wrap;
}

.league-action-btn {
  padding: 8px 16px;
  border-radius: 8px;
  font-size: 16px;
  font-weight: 600;
  cursor: pointer;
  border: 1px solid transparent;
  background: #061da1;
  color: #fff;
  transition: background 0.2s, opacity 0.2s;
}

.league-action-btn:hover,
.league-action-btn.outline:hover,
.league-action-btn.link:hover {
  background: inherit;
  color: inherit;
  transform: none;
  box-shadow: none;
}

.league-action-btn:hover i,
.league-action-btn:hover span {
  color: inherit;
}

.league-action-btn:active {
  opacity: 0.8;
  transform: none;
}

.league-action-btn.outline {
  background: #fff;
  color: #061da1;
  border-color: #061da1;
}

.league-action-btn.outline:hover {
  background: #fff;
  color: #061da1;
}

.league-action-btn.link {
  background: #eef1ff;
  color: #061da1;
  border-color: #eef1ff;
}

.league-action-btn.link:hover {
  background: #eef1ff;
  color: #061da1;
}

.league-action-btn.link:active {
  background: #dde3ff;
  opacity: 1;
}

/* 팀 리그 일정 */
.league-schedule-section {
  margin-top: 4px;
}

.sub-section-title {
  font-size: 18px;
  font-weight: 700;
  color: #333;
  margin: 0 0 12px;
}

.league-match-card {
  background: #fff;
  border: 1px solid #eee;
  border-radius: 12px;
  padding: 14px 16px;
  margin-bottom: 20px;
}

.league-match-date {
  font-size: 17px;
  font-weight: 700;
  color: #333;
  margin-bottom: 4px;
}

.league-match-venue {
  font-size: 15px;
  color: #4CAF50;
  font-weight: 600;
  margin-bottom: 12px;
}

.league-match-teams {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  position: relative;
}

.lm-team {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  flex: 1;
}

.lm-team-logo {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  object-fit: cover;
  border: 2px solid #e0e0e0;
}

.lm-team-name {
  font-size: 15px;
  font-weight: 600;
  color: #333;
  text-align: center;
}

.lm-center {
  flex-shrink: 0;
}

.lm-vs {
  font-size: 19px;
  font-weight: 800;
  color: #061da1;
}

.lm-score {
  font-size: 20px;
  font-weight: 800;
  color: #f08717;
}

.lm-arrow {
  position: absolute;
  right: 0;
  color: #ccc;
  font-size: 19px;
}

/* ========================================
   회원정보 Tab
   ======================================== */
.members-stats {
  background: #f8f9fb;
  border-radius: 10px;
  padding: 14px 16px;
  margin-bottom: 16px;
}

.stat-line {
  font-size: 16px;
  color: #555;
  margin: 0 0 4px;
  line-height: 1.6;
}

.stat-line:last-child {
  margin-bottom: 0;
}

.stat-bullet {
  color: #061da1;
  font-weight: 700;
  margin-right: 4px;
}

.members-list {
  display: flex;
  flex-direction: column;
}

.member-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 0;
  border-bottom: 1px solid #f0f0f0;
  cursor: pointer;
}

.member-item:last-child {
  border-bottom: none;
}

.member-avatar {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  object-fit: cover;
  flex-shrink: 0;
}

.member-info {
  flex: 1;
}

.member-name-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.member-name {
  font-size: 18px;
  font-weight: 600;
  color: #333;
}

.member-role-badge {
  padding: 2px 10px;
  border-radius: 10px;
  font-size: 15px;
  font-weight: 700;
}

.role-owner {
  background: #fff3e0;
  color: #f08717;
}

.role-member {
  background: #e8f5e9;
  color: #4CAF50;
}

.member-leave-badge {
  margin-left: 6px;
  padding: 2px 8px;
  border-radius: 10px;
  font-size: 15px;
  font-weight: 600;
  background: #fdecea;
  color: #e53935;
}

.member-go-arrow {
  flex-shrink: 0;
  cursor: pointer;
  padding: 4px;
}

.go-arrow-icon {
  font-size: 22px;
  font-weight: 800;
  color: #f08717;
}

.role-member + .member-name ~ .member-go-arrow .go-arrow-icon {
  color: #4CAF50;
}

/* ========================================
   광고내역 Tab
   ======================================== */

/* 배너 목록 */
.sponsor-banner-area {
  margin-bottom: 16px;
}

.sponsor-banner-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.sponsor-banner-item {
  border-radius: 12px;
  overflow: hidden;
}

.banner-link {
  display: block;
}

.sponsor-banner-img {
  width: 100%;
  height: 200px;
  object-fit: cover;
  border-radius: 12px;
}

.sponsor-banner-desc {
  margin: 8px 4px 0;
  font-size: 16px;
  color: #555;
  line-height: 1.5;
  white-space: pre-line;
}

.sponsor-banner-placeholder {
  margin-bottom: 16px;
}

.banner-placeholder-inner {
  background: #f5f5f5;
  border-radius: 12px;
  height: 200px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #ccc;
}

.banner-placeholder-inner i {
  font-size: 40px;
  margin-bottom: 8px;
}

.banner-placeholder-inner p {
  font-size: 16px;
  margin: 0;
}

/* 광고 멤버 리스트 */
.sponsor-member-list {
  display: flex;
  flex-direction: column;
}

.sponsor-member-item {
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 0;
  border-bottom: 1px solid #f0f0f0;
}

.sponsor-member-item:last-child {
  border-bottom: none;
}

.sponsor-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  object-fit: cover;
  flex-shrink: 0;
  margin-top: 1px;
}

.sponsor-role-badge {
  flex-shrink: 0;
  padding: 1px 7px;
  border-radius: 8px;
  font-size: 15px;
  font-weight: 700;
}

.badge-owner { background: #fff3e0; color: #f08717; }
.badge-regular { background: #e8f4fd; color: #1890ff; }
.badge-onetime { background: #e8f5e9; color: #4CAF50; }

.sponsor-member-name {
  flex-shrink: 0;
  font-size: 17px;
  font-weight: 600;
  color: #222;
  max-width: 72px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sponsor-member-amount {
  flex-shrink: 0;
  font-size: 16px;
  font-weight: 700;
  color: #061da1;
}

.sponsor-member-message {
  flex: 1;
  min-width: 0;
  font-size: 15px;
  color: #666;
  line-height: 1.4;
  word-break: break-word;
  white-space: pre-wrap;
}

.sponsor-member-date {
  flex-shrink: 0;
  font-size: 15px;
  color: #bbb;
  white-space: nowrap;
}

.sponsor-member-item .go-arrow-icon {
  flex-shrink: 0;
  font-size: 17px;
  color: #ccc;
}

/* ========================================
   FAB
   ======================================== */
.team-fab {
  position: fixed;
  bottom: calc(100px + var(--sab));
  right: 20px;
  width: 56px;
  height: 56px;
  border-radius: 50%;
  background: #061da1;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 28px;
  box-shadow: 0 4px 14px rgba(6, 29, 161, 0.4);
  cursor: pointer;
  z-index: 100;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.team-fab:active {
  transform: scale(0.92);
  box-shadow: 0 2px 8px rgba(6, 29, 161, 0.3);
}

/* ========================================
   Action Modal
   ======================================== */
.action-modal-overlay {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.5);
  z-index: 1100;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.action-modal-sheet {
  width: 100%;
  max-width: 480px;
  /* 작은 화면에서 위가 잘리고 스크롤이 안 되던 것 수정(2026-12-04) */
  max-height: calc(var(--vh, 1vh) * 85);
  overflow-y: auto;
  overscroll-behavior: contain;
  -webkit-overflow-scrolling: touch;
  background: #fff;
  border-radius: 20px 20px 0 0;
  padding: 24px 20px calc(32px + 70px + env(safe-area-inset-bottom));
  box-shadow: 0 -4px 20px rgba(0, 0, 0, 0.12);
}

.action-modal-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.action-modal-title {
  font-size: 20px;
  font-weight: 700;
  color: #333;
}

.action-modal-close {
  font-size: 22px;
  color: #999;
  cursor: pointer;
  padding: 4px;
}

.action-modal-close:active {
  color: #333;
}

.action-modal-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.action-modal-btn {
  width: 100%;
  padding: 16px;
  border: 1px solid #eee;
  border-radius: 12px;
  background: #fff;
  font-size: 18px;
  font-weight: 600;
  color: #333;
  cursor: pointer;
  text-align: center;
  transition: background 0.15s ease;
}

.action-modal-btn:active {
  background: #f5f5f5;
}

/* ========================================
   구단주 정보 모달
   ======================================== */
.owner-info-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 24px 16px;
  gap: 10px;
}

.owner-info-avatar {
  width: 72px;
  height: 72px;
  border-radius: 50%;
  object-fit: cover;
  border: 3px solid #e8eaf6;
}

.owner-info-name {
  font-size: 20px;
  font-weight: 800;
  color: #111;
}

.owner-info-stat {
  display: flex;
  justify-content: space-between;
  align-items: center;
  width: 100%;
  padding: 8px 0;
  border-bottom: 1px solid #f0f0f0;
  font-size: 17px;
}

.owner-info-stat:last-child {
  border-bottom: none;
}

.owner-stat-label {
  color: #888;
}

.owner-stat-value {
  font-weight: 700;
  color: #111;
}

.owner-info-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 32px 16px;
  gap: 8px;
}

.owner-info-empty-icon {
  font-size: 36px;
}

.owner-info-empty-text {
  font-size: 19px;
  font-weight: 700;
  color: #333;
}

.owner-info-empty-desc {
  font-size: 16px;
  color: #999;
  text-align: center;
  line-height: 1.5;
}

/* ========================================
   글쓰기 모달
   ======================================== */
.write-modal-overlay {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.5);
  z-index: 1100;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.write-modal-sheet {
  width: 100%;
  max-width: 480px;
  background: #fff;
  border-radius: 20px 20px 0 0;
  max-height: calc(var(--vh, 1vh) * 90);
  overflow-y: auto;
  overscroll-behavior: contain;
  -webkit-overflow-scrolling: touch;
  padding-bottom: calc(80px + env(safe-area-inset-bottom));
}

.write-modal-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 20px 20px 0;
}

.write-modal-title {
  font-size: 20px;
  font-weight: 700;
  color: #333;
}

.write-modal-close {
  font-size: 22px;
  color: #999;
  cursor: pointer;
  padding: 4px;
}

.write-modal-body {
  padding: 20px;
}

.write-field {
  margin-bottom: 14px;
}

.write-input {
  width: 100%;
  padding: 12px 14px;
  border: 1px solid #e0e0e0;
  border-radius: 10px;
  font-size: 17px;
  outline: none;
  box-sizing: border-box;
}

.write-input:focus {
  border-color: #061da1;
}

.write-textarea {
  width: 100%;
  padding: 12px 14px;
  border: 1px solid #e0e0e0;
  border-radius: 10px;
  font-size: 17px;
  outline: none;
  resize: vertical;
  box-sizing: border-box;
  font-family: inherit;
}

.write-textarea:focus {
  border-color: #061da1;
}

.write-image-field {
  margin-bottom: 14px;
}

.write-image-upload {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 20px;
  border: 2px dashed #e0e0e0;
  border-radius: 10px;
  color: #bbb;
  font-size: 17px;
  cursor: pointer;
  transition: border-color 0.2s;
}

.write-image-upload:active {
  border-color: #061da1;
  color: #061da1;
}

.write-image-preview {
  position: relative;
  border-radius: 10px;
  overflow: hidden;
}

.write-image-preview img {
  width: 100%;
  max-height: 200px;
  object-fit: cover;
}

.remove-image {
  position: absolute;
  top: 8px;
  right: 8px;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: rgba(0, 0, 0, 0.6);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  font-size: 17px;
}

.write-notice-field {
  margin-bottom: 14px;
  padding: 10px 14px;
  background: #f0f3ff;
  border-radius: 10px;
  border: 1px solid #dde3ff;
}

.notice-checkbox {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 17px;
  color: #555;
  cursor: pointer;
}

.notice-checkbox input[type="checkbox"] {
  width: 18px;
  height: 18px;
  accent-color: #061da1;
}

.write-modal-footer {
  display: flex;
  gap: 10px;
  padding: 0 20px 32px;
}

.write-cancel-btn {
  flex: 1;
  padding: 14px;
  border: 1px solid #e0e0e0;
  border-radius: 12px;
  background: #fff;
  font-size: 18px;
  font-weight: 600;
  color: #666;
  cursor: pointer;
}

.write-submit-btn {
  flex: 1;
  padding: 14px;
  border: none;
  border-radius: 12px;
  background: #061da1;
  color: #fff;
  font-size: 18px;
  font-weight: 600;
  cursor: pointer;
}

.write-submit-btn:disabled {
  background: #ccc;
  cursor: not-allowed;
}

/* ========================================
   Transitions
   ======================================== */
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.25s ease;
}

.fade-enter,
.fade-leave-to {
  opacity: 0;
}

.slide-up-enter-active {
  transition: transform 0.3s ease;
}

.slide-up-leave-active {
  transition: transform 0.2s ease;
}

.slide-up-enter {
  transform: translateY(100%);
}

.slide-up-leave-to {
  transform: translateY(100%);
}

/* ===== Section Overrides ===== */
.league-header {
  margin-bottom: 0;
}

.team-page-view .league-section {
  padding-top: 30px !important;
  overflow: hidden !important;
  display: flex;
  flex-direction: column;
}

.team-page-view .league-section-content {
  display: flex;
  flex-direction: column;
  flex: 1;
  overflow: hidden;
  min-height: 0;
}

.team-page-view .team-owner-bar {
  flex-shrink: 0;
}

.team-page-view .team-tab-nav {
  flex-shrink: 0;
}

.team-page-view .team-tab-content {
  flex: 1;
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  min-height: 0;
}

/* ===== Slick Dots Override ===== */
::v-deep .slick-dots {
  bottom: 8px;
}

::v-deep .slick-dots li button:before {
  color: #fff;
  opacity: 0.5;
}

::v-deep .slick-dots li.slick-active button:before {
  color: #fff;
  opacity: 1;
}
</style>
