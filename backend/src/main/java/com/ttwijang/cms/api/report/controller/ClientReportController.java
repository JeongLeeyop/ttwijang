package com.ttwijang.cms.api.report.controller;

import java.util.List;

import javax.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ttwijang.cms.api.report.dto.ReportDto;
import com.ttwijang.cms.api.report.service.ReportService;
import com.ttwijang.cms.oauth.SinghaUser;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/client")
@RequiredArgsConstructor
public class ClientReportController {

    private final ReportService reportService;

    @PostMapping("/report")
    public ResponseEntity report(
            @AuthenticationPrincipal SinghaUser authUser,
            @RequestBody @Valid ReportDto.Add dto) {
        if (authUser == null || authUser.getUser() == null) {
            return ResponseEntity.status(401).build();
        }
        reportService.report(dto, authUser.getUser().getUid());
        return ResponseEntity.ok().build();
    }

    @GetMapping("/block")
    public ResponseEntity<List<ReportDto.BlockedUser>> blockedUsers(@AuthenticationPrincipal SinghaUser authUser) {
        if (authUser == null || authUser.getUser() == null) {
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok(reportService.blockedUsers(authUser.getUser().getUid()));
    }

    @PostMapping("/block/{userUid}")
    public ResponseEntity block(
            @AuthenticationPrincipal SinghaUser authUser,
            @PathVariable("userUid") String userUid) {
        if (authUser == null || authUser.getUser() == null) {
            return ResponseEntity.status(401).build();
        }
        reportService.block(authUser.getUser().getUid(), userUid);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/block/{userUid}")
    public ResponseEntity unblock(
            @AuthenticationPrincipal SinghaUser authUser,
            @PathVariable("userUid") String userUid) {
        if (authUser == null || authUser.getUser() == null) {
            return ResponseEntity.status(401).build();
        }
        reportService.unblock(authUser.getUser().getUid(), userUid);
        return ResponseEntity.ok().build();
    }
}
