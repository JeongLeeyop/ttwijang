package com.ttwijang.cms.api.report.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ttwijang.cms.entity.ContentReport;

public interface ContentReportRepository extends JpaRepository<ContentReport, String> {

    boolean existsByReporterUidAndTargetTypeAndTargetUid(String reporterUid, ContentReport.TargetType targetType, String targetUid);

    @Query("SELECT r.targetUid FROM ContentReport r WHERE r.reporterUid = :reporterUid AND r.targetType = :targetType")
    List<String> findTargetUids(@Param("reporterUid") String reporterUid, @Param("targetType") ContentReport.TargetType targetType);

    Page<ContentReport> findByStatus(ContentReport.Status status, Pageable pageable);

    List<ContentReport> findByTargetTypeAndTargetUidAndStatus(ContentReport.TargetType targetType, String targetUid, ContentReport.Status status);
}
