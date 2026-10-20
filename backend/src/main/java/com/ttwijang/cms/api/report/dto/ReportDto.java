package com.ttwijang.cms.api.report.dto;

import java.time.LocalDateTime;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

import com.ttwijang.cms.entity.ContentReport;

import lombok.Data;

public class ReportDto {

    @Data
    public static class Add {
        @NotNull(message = "신고 대상 유형을 입력하세요.")
        private ContentReport.TargetType targetType;
        @NotBlank(message = "신고 대상을 입력하세요.")
        private String targetUid;
        @NotBlank(message = "신고 사유를 선택하세요.")
        @Size(max = 50)
        private String reason;
        @Size(max = 500)
        private String reasonDetail;
        // true면 신고와 함께 작성자 차단
        private boolean blockUser;
    }

    @Data
    public static class AdminList {
        private String uid;
        private ContentReport.TargetType targetType;
        private String targetUid;
        private String targetUserUid;
        private String targetUserName;
        private String targetContent;
        private String reporterUid;
        private String reporterName;
        private String reason;
        private String reasonDetail;
        private ContentReport.Status status;
        private LocalDateTime createDate;
        private LocalDateTime processDate;
    }

    @Data
    public static class BlockedUser {
        private String userUid;
        private String name;
        private LocalDateTime createDate;
    }
}
