package com.ttwijang.cms.api.participant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 경기 참여자 연락처 — 그 경기를 운영하는 팀 운영자·매니저에게만 내려준다.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "참여자 연락처·간단 정보")
public class ParticipantContactDto {
    @Schema(description = "사용자 UID")
    private String uid;

    @Schema(description = "이름")
    private String name;

    @Schema(description = "휴대폰 번호")
    private String phone;

    @Schema(description = "성별 (0=남자, 1=여자)")
    private Integer gender;

    @Schema(description = "나이(만)")
    private Integer age;

    @Schema(description = "참여 구분 (게스트 / 팀 이름)")
    private String role;

    @Schema(description = "포지션(게스트 신청 시 입력)")
    private String position;

    @Schema(description = "프로필 이미지 URL")
    private String profileImageUrl;
}
