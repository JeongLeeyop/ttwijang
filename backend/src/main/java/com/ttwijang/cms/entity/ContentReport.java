package com.ttwijang.cms.entity;

import java.io.Serializable;
import java.time.LocalDateTime;

import javax.persistence.*;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.GenericGenerator;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 게시글/댓글 신고 — App Store 심사 1.2(사용자 생성 콘텐츠) 대응.
 * 신고한 사용자에게는 해당 콘텐츠가 즉시 숨겨지고, 관리자가 확인 후 콘텐츠를 내리거나 기각한다.
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "content_report")
public class ContentReport implements Serializable {

    private static final long serialVersionUID = 1L;

    public enum TargetType { POST, COMMENT }

    // PENDING: 접수, REMOVED: 콘텐츠 삭제 처리, DISMISSED: 기각
    public enum Status { PENDING, REMOVED, DISMISSED }

    @Id
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "uuid2")
    private String uid;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", length = 20, nullable = false)
    private TargetType targetType;

    // 신고 대상 게시글/댓글 UID
    @Column(name = "target_uid", nullable = false)
    private String targetUid;

    // 신고 대상 작성자 UID
    @Column(name = "target_user_uid")
    private String targetUserUid;

    // 신고 시점의 내용 스냅샷 — 작성자가 수정/삭제해도 관리자가 확인할 수 있게
    @Column(name = "target_content", columnDefinition = "TEXT")
    private String targetContent;

    @Column(name = "reporter_uid", nullable = false)
    private String reporterUid;

    @Column(length = 50)
    private String reason;

    @Column(name = "reason_detail", length = 500)
    private String reasonDetail;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    @Builder.Default
    private Status status = Status.PENDING;

    @CreationTimestamp
    @Column(name = "create_date")
    private LocalDateTime createDate;

    @Column(name = "process_date")
    private LocalDateTime processDate;
}
