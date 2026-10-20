package com.ttwijang.cms.api.report.service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.comment.repository.CommentRepository;
import com.ttwijang.cms.api.post.repository.PostRepository;
import com.ttwijang.cms.api.report.dto.ReportDto;
import com.ttwijang.cms.api.report.repository.ContentReportRepository;
import com.ttwijang.cms.api.report.repository.UserBlockRepository;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.entity.Comment;
import com.ttwijang.cms.entity.ContentReport;
import com.ttwijang.cms.entity.Post;
import com.ttwijang.cms.entity.User;
import com.ttwijang.cms.entity.UserBlock;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final ContentReportRepository contentReportRepository;
    private final UserBlockRepository userBlockRepository;
    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final UserRepository userRepository;

    /** 게시글/댓글 신고 — 같은 대상을 다시 신고하면 무시. blockUser면 작성자도 차단 */
    @Transactional
    public void report(ReportDto.Add dto, String reporterUid) {
        String targetUserUid;
        String targetContent;
        if (dto.getTargetType() == ContentReport.TargetType.POST) {
            Post post = postRepository.findById(dto.getTargetUid())
                    .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 게시글입니다."));
            targetUserUid = post.getUserUid();
            targetContent = post.getTitle() + "\n" + (post.getContent() == null ? "" : post.getContent());
        } else {
            Comment comment = commentRepository.findById(dto.getTargetUid())
                    .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 댓글입니다."));
            targetUserUid = comment.getUserUid();
            targetContent = comment.getContents();
        }
        if (reporterUid.equals(targetUserUid)) {
            throw new IllegalArgumentException("본인이 작성한 글은 신고할 수 없습니다.");
        }

        if (!contentReportRepository.existsByReporterUidAndTargetTypeAndTargetUid(reporterUid, dto.getTargetType(), dto.getTargetUid())) {
            contentReportRepository.save(ContentReport.builder()
                    .targetType(dto.getTargetType())
                    .targetUid(dto.getTargetUid())
                    .targetUserUid(targetUserUid)
                    .targetContent(targetContent)
                    .reporterUid(reporterUid)
                    .reason(dto.getReason())
                    .reasonDetail(dto.getReasonDetail())
                    .build());
        }

        if (dto.isBlockUser() && targetUserUid != null) {
            block(reporterUid, targetUserUid);
        }
    }

    @Transactional
    public void block(String blockerUid, String blockedUid) {
        if (blockerUid.equals(blockedUid)) {
            throw new IllegalArgumentException("본인은 차단할 수 없습니다.");
        }
        if (!userRepository.existsById(blockedUid)) {
            throw new IllegalArgumentException("존재하지 않는 사용자입니다.");
        }
        if (userBlockRepository.findByBlockerUidAndBlockedUid(blockerUid, blockedUid).isPresent()) return;
        userBlockRepository.save(UserBlock.builder().blockerUid(blockerUid).blockedUid(blockedUid).build());
    }

    @Transactional
    public void unblock(String blockerUid, String blockedUid) {
        userBlockRepository.findByBlockerUidAndBlockedUid(blockerUid, blockedUid)
                .ifPresent(userBlockRepository::delete);
    }

    @Transactional(readOnly = true)
    public List<ReportDto.BlockedUser> blockedUsers(String blockerUid) {
        return userBlockRepository.findByBlockerUidOrderByCreateDateDesc(blockerUid).stream().map(b -> {
            ReportDto.BlockedUser dto = new ReportDto.BlockedUser();
            dto.setUserUid(b.getBlockedUid());
            dto.setName(userRepository.findById(b.getBlockedUid()).map(User::getActualName).orElse("알 수 없음"));
            dto.setCreateDate(b.getCreateDate());
            return dto;
        }).collect(Collectors.toList());
    }

    /** 목록에서 빼야 할 작성자 UID — 내가 차단한 사용자 */
    @Transactional(readOnly = true)
    public List<String> blockedUids(String userUid) {
        if (userUid == null) return Collections.emptyList();
        return userBlockRepository.findBlockedUids(userUid);
    }

    /** 목록에서 빼야 할 콘텐츠 UID — 내가 신고한 게시글/댓글 */
    @Transactional(readOnly = true)
    public List<String> reportedTargetUids(String userUid, ContentReport.TargetType targetType) {
        if (userUid == null) return Collections.emptyList();
        return contentReportRepository.findTargetUids(userUid, targetType);
    }

    @Transactional(readOnly = true)
    public Page<ReportDto.AdminList> adminList(ContentReport.Status status, Pageable pageable) {
        Page<ContentReport> page = status == null
                ? contentReportRepository.findAll(pageable)
                : contentReportRepository.findByStatus(status, pageable);
        return page.map(r -> {
            ReportDto.AdminList dto = new ReportDto.AdminList();
            dto.setUid(r.getUid());
            dto.setTargetType(r.getTargetType());
            dto.setTargetUid(r.getTargetUid());
            dto.setTargetUserUid(r.getTargetUserUid());
            dto.setTargetUserName(r.getTargetUserUid() == null ? null
                    : userRepository.findById(r.getTargetUserUid()).map(User::getActualName).orElse(null));
            dto.setTargetContent(r.getTargetContent());
            dto.setReporterUid(r.getReporterUid());
            dto.setReporterName(userRepository.findById(r.getReporterUid()).map(User::getActualName).orElse(null));
            dto.setReason(r.getReason());
            dto.setReasonDetail(r.getReasonDetail());
            dto.setStatus(r.getStatus());
            dto.setCreateDate(r.getCreateDate());
            dto.setProcessDate(r.getProcessDate());
            return dto;
        });
    }

    /**
     * 관리자 처리. REMOVED면 대상 콘텐츠를 내리고(게시글은 delete_status, 댓글은 삭제)
     * 같은 대상에 쌓인 다른 미처리 신고도 함께 REMOVED로 닫는다.
     */
    @Transactional
    public void process(String reportUid, ContentReport.Status status) {
        if (status == ContentReport.Status.PENDING) {
            throw new IllegalArgumentException("처리 상태를 선택하세요.");
        }
        ContentReport report = contentReportRepository.findById(reportUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 신고입니다."));
        LocalDateTime now = LocalDateTime.now();

        if (status == ContentReport.Status.REMOVED) {
            if (report.getTargetType() == ContentReport.TargetType.POST) {
                postRepository.findById(report.getTargetUid()).ifPresent(post -> post.setDeleteStatus(true));
            } else {
                commentRepository.findById(report.getTargetUid()).ifPresent(commentRepository::delete);
            }
            contentReportRepository.findByTargetTypeAndTargetUidAndStatus(
                    report.getTargetType(), report.getTargetUid(), ContentReport.Status.PENDING)
                    .forEach(r -> {
                        r.setStatus(ContentReport.Status.REMOVED);
                        r.setProcessDate(now);
                    });
        }
        report.setStatus(status);
        report.setProcessDate(now);
    }
}
