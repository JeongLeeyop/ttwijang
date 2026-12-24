package com.ttwijang.cms.api.report.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ttwijang.cms.api.report.dto.ReportDto;
import com.ttwijang.cms.api.report.service.ReportService;
import com.ttwijang.cms.entity.ContentReport;

import lombok.RequiredArgsConstructor;

/** 관리자 — 신고 목록 확인 및 처리(콘텐츠 삭제/기각) */
@RestController
@RequestMapping("/api/report")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ROLE_ADMIN')")
    public ResponseEntity<Page<ReportDto.AdminList>> list(
            @RequestParam(value = "status", required = false) ContentReport.Status status,
            @PageableDefault(size = 20, direction = Direction.DESC, sort = {"createDate"}) Pageable pageable) {
        return ResponseEntity.ok(reportService.adminList(status, pageable));
    }

    @PutMapping("{uid}/{status}")
    @PreAuthorize("hasAnyRole('ROLE_ADMIN')")
    public ResponseEntity process(
            @PathVariable("uid") String uid,
            @PathVariable("status") ContentReport.Status status) {
        reportService.process(uid, status);
        return ResponseEntity.ok().build();
    }
}
