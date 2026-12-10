package com.ttwijang.cms.api.participant.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.ttwijang.cms.api.participant.dto.ParticipantContactDto;
import com.ttwijang.cms.api.participant.service.ParticipantContactService;
import com.ttwijang.cms.oauth.SinghaUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "Participant", description = "경기 참여자 연락처")
@RestController
@RequestMapping("/api/participant-contact")
@RequiredArgsConstructor
public class ParticipantContactController {

    private final ParticipantContactService participantContactService;

    @Operation(summary = "참여자 연락처 조회 (경기 운영 팀 운영자·매니저 전용)", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping
    public ResponseEntity<ParticipantContactDto> getContact(
            @RequestParam String type,
            @RequestParam String refUid,
            @RequestParam String userUid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        return ResponseEntity.ok(participantContactService.getContact(type, refUid, userUid, userDetails.getUser().getUid()));
    }
}
