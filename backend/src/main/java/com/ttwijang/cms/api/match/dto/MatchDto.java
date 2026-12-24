package com.ttwijang.cms.api.match.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

import com.ttwijang.cms.entity.FutsalMatch;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

public class MatchDto {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "매치 생성 요청")
    public static class CreateRequest {
        @NotBlank(message = "주최 팀 UID는 필수입니다")
        @Schema(description = "주최 팀 UID", required = true)
        private String hostTeamUid;

        @NotNull(message = "매치 타입은 필수입니다")
        @Schema(description = "매치 타입 (FRIENDLY: 친선경기, FREE: 자체경기)", required = true)
        private FutsalMatch.MatchType matchType;

        @NotBlank(message = "매치 방식은 필수입니다")
        @Schema(description = "매치 방식 (4vs4, 5vs5, 6vs6, 7vs7)", required = true)
        private String matchFormat;

        @NotNull(message = "경기 일자는 필수입니다")
        @Schema(description = "경기 일자", required = true)
        private LocalDate matchDate;

        @NotNull(message = "경기 시작 시간은 필수입니다")
        @Schema(description = "경기 시작 시간", required = true)
        private LocalTime matchTime;

        @Schema(description = "경기 소요 시간 (1, 2, 3, 4시간)")
        private Integer durationHours;

        @NotBlank(message = "구장명은 필수입니다")
        @Schema(description = "구장명", required = true)
        private String stadiumName;

        @Schema(description = "구장 주소")
        private String stadiumAddress;

        @Schema(description = "참가비 (팀당)")
        private Integer fee;

        @Schema(description = "활동 지역 - 도/시")
        private String regionSido;

        @Schema(description = "활동 지역 - 시/군/구")
        private String regionSigungu;

        @Schema(description = "추가 안내 사항")
        private String additionalInfo;

        @Schema(description = "매치 규칙")
        private String matchRules;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "매치 목록 응답")
    public static class ListResponse {
        @Schema(description = "매치 UID")
        private String uid;

        @Schema(description = "주최 팀 UID")
        private String hostTeamUid;

        @Schema(description = "주최 팀 이름")
        private String hostTeamName;

        @Schema(description = "주최 팀 로고 URL")
        private String hostTeamLogoUrl;

        @Schema(description = "주최 팀 매너 점수")
        private Double hostTeamMannerScore;

        @Schema(description = "매치 타입")
        private FutsalMatch.MatchType matchType;

        @Schema(description = "매치 방식")
        private String matchFormat;

        @Schema(description = "경기 일자")
        private LocalDate matchDate;

        @Schema(description = "경기 시간")
        private LocalTime matchTime;

        @Schema(description = "경기 소요 시간 (시간) — 화면이 경기 끝 시각을 계산할 때 쓴다")
        private Integer durationHours;

        @Schema(description = "구장명")
        private String stadiumName;

        @Schema(description = "활동 지역")
        private String region;

        @Schema(description = "참가비")
        private Integer fee;

        @Schema(description = "매치 상태")
        private FutsalMatch.FutsalMatchStatus status;

        @Schema(description = "최대 인원 (양팀 합산)")
        private Integer maxPlayers;

        @Schema(description = "현재 승인된 인원")
        private Integer currentPlayers;

        @Schema(description = "게스트 모집 여부")
        private Boolean hasGuestRecruitment;

        @Schema(description = "게스트 현재 모집 인원")
        private Integer guestCurrentMembers;

        @Schema(description = "게스트 최대 모집 인원")
        private Integer guestMaxMembers;

        @Schema(description = "주최 팀 승인 멤버 수")
        private Integer teamMemberCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "매치 상세 응답")
    public static class DetailResponse {
        @Schema(description = "매치 UID")
        private String uid;

        @Schema(description = "주최 팀 UID")
        private String hostTeamUid;

        @Schema(description = "주최 팀 이름")
        private String hostTeamName;

        @Schema(description = "주최 팀 로고 URL")
        private String hostTeamLogoUrl;

        @Schema(description = "주최 팀 매너 점수")
        private Double hostTeamMannerScore;

        @Schema(description = "상대 팀 UID")
        private String guestTeamUid;

        @Schema(description = "상대 팀 이름")
        private String guestTeamName;

        @Schema(description = "상대 팀 로고 URL")
        private String guestTeamLogoUrl;

        @Schema(description = "매치 타입")
        private FutsalMatch.MatchType matchType;

        @Schema(description = "매치 방식")
        private String matchFormat;

        @Schema(description = "경기 일자")
        private LocalDate matchDate;

        @Schema(description = "경기 시간")
        private LocalTime matchTime;

        @Schema(description = "경기 소요 시간")
        private Integer durationHours;

        @Schema(description = "구장명")
        private String stadiumName;

        @Schema(description = "구장 주소")
        private String stadiumAddress;

        @Schema(description = "참가비")
        private Integer fee;

        @Schema(description = "활동 지역 - 도/시")
        private String regionSido;

        @Schema(description = "활동 지역 - 시/군/구")
        private String regionSigungu;

        @Schema(description = "추가 안내 사항")
        private String additionalInfo;

        @Schema(description = "홈팀 득점")
        private Integer homeScore;

        @Schema(description = "원정팀 득점")
        private Integer awayScore;

        @Schema(description = "매치 상태")
        private FutsalMatch.FutsalMatchStatus status;

        @Schema(description = "최대 인원 (양팀 합산)")
        private Integer maxPlayers;

        @Schema(description = "현재 승인된 인원")
        private Integer currentPlayers;

        @Schema(description = "참여자 명단")
        private List<ParticipantInfo> participants;

        @Schema(description = "이미 신청했는지 여부")
        private Boolean alreadyApplied;

        @Schema(description = "현재 사용자가 팀 운영자인지 여부")
        private Boolean isTeamOwner;

        @Schema(description = "현재 사용자가 매너 점수를 이미 평가했는지 여부")
        private Boolean hasRatedManner;

        @Schema(description = "상대 팀 매너 점수")
        private Double guestTeamMannerScore;

        @Schema(description = "생성일")
        private LocalDateTime createdDate;

        @Schema(description = "매치 규칙")
        private String matchRules;

        @Schema(description = "홈팀 성별 (0:남, 1:여, 2:무관)")
        private Integer genderType;

        @Schema(description = "홈팀 연령대 비트마스크")
        private Integer ageGroups;

        @Schema(description = "홈팀 최고 리그 순위")
        private Integer leagueRanking;

        @Schema(description = "스코어 입력을 위임받은 참석자 UID (없으면 null)")
        private String scoreDelegateUid;

        @Schema(description = "스코어 입력을 위임받은 참석자 이름")
        private String scoreDelegateName;

        @Schema(description = "현재 사용자가 스코어를 입력할 수 있는지 (운영진 또는 위임받은 참석자)")
        private Boolean canEditScore;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "참여자 정보")
    public static class ParticipantInfo {
        @Schema(description = "사용자 UID")
        private String uid;

        @Schema(description = "이름")
        private String name;

        @Schema(description = "팀 이름")
        private String teamName;

        @Schema(description = "프로필 이미지 URL")
        private String profileImageUrl;

        @Schema(description = "게스트 참가자 여부 (게스트는 스코어 입력 위임 대상이 아니다)")
        private Boolean guest;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "스코어 입력 위임 요청")
    public static class ScoreDelegateRequest {
        @Schema(description = "위임받을 참석자 UID. 비우면 위임 해제")
        private String delegateUserUid;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "스코어 입력 요청 (경기 상태는 바꾸지 않는다)")
    public static class ScoreRequest {
        @javax.validation.constraints.NotNull(message = "홈팀 득점을 입력해주세요")
        @javax.validation.constraints.Min(value = 0, message = "득점은 0 이상이어야 합니다")
        @javax.validation.constraints.Max(value = 99, message = "득점이 너무 큽니다")
        private Integer homeScore;

        @javax.validation.constraints.NotNull(message = "원정팀 득점을 입력해주세요")
        @javax.validation.constraints.Min(value = 0, message = "득점은 0 이상이어야 합니다")
        @javax.validation.constraints.Max(value = 99, message = "득점이 너무 큽니다")
        private Integer awayScore;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "경기 종료 및 결과 입력 요청")
    public static class CompleteMatchRequest {
        @NotBlank(message = "매치 UID는 필수입니다")
        @Schema(description = "매치 UID", required = true)
        private String matchUid;

        @Schema(description = "홈팀 득점")
        private Integer homeScore;

        @Schema(description = "원정팀 득점")
        private Integer awayScore;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "매치 신청 요청")
    public static class ApplyRequest {
        @NotBlank(message = "매치 UID는 필수입니다")
        @Schema(description = "매치 UID", required = true)
        private String matchUid;

        @NotBlank(message = "신청 팀 UID는 필수입니다")
        @Schema(description = "신청 팀 UID", required = true)
        private String applicantTeamUid;

        @Schema(description = "신청 메시지")
        private String message;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "내 매치 신청 내역 응답")
    public static class MyApplicationResponse {
        private String applicationUid;
        private String matchUid;
        private String hostTeamName;
        private String stadiumName;
        private java.time.LocalDate matchDate;
        private String matchTime;
        private String matchType;
        private String matchFormat;
        private String matchStatus;
        private String applicationStatus;
        private java.time.LocalDateTime appliedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "매치 수정 요청")
    public static class UpdateRequest {
        @Schema(description = "경기 일자")
        private LocalDate matchDate;

        @Schema(description = "경기 시작 시간")
        private LocalTime matchTime;

        @Schema(description = "경기 소요 시간")
        private Integer durationHours;

        @Schema(description = "구장명")
        private String stadiumName;

        @Schema(description = "구장 주소")
        private String stadiumAddress;

        @Schema(description = "매치 방식 (4vs4, 5vs5, 6vs6, 7vs7)")
        private String matchFormat;

        @Schema(description = "참가비")
        private Integer fee;

        @Schema(description = "추가 안내 사항")
        private String additionalInfo;

        @Schema(description = "매치 규칙")
        private String matchRules;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "매치 설정 응답")
    public static class ConfigResponse {
        @Schema(description = "취소 가능 기준일 (경기 N일 전까지)")
        private int cancelDaysBeforeMatch;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "매치 설정 수정 요청 (관리자 전용)")
    public static class ConfigUpdateRequest {
        @NotNull(message = "취소 가능 기준일은 필수입니다")
        @Schema(description = "취소 가능 기준일 (경기 N일 전까지)", required = true)
        private Integer cancelDaysBeforeMatch;
    }
}
