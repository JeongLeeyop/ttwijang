package com.ttwijang.cms.api.comment.dto.search;

import java.util.ArrayList;
import java.util.List;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.Predicate;
import com.ttwijang.cms.entity.QComment;

import org.springframework.util.StringUtils;

import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class CommentSearch {
    private String searchType;
    private String searchValue;
    private String postUid;

    // 클라이언트 조회 시 서버에서 채움 — 내가 차단한 작성자, 내가 신고한 댓글 제외 (ClientCommentController)
    private List<String> excludeUserUids = new ArrayList<>();
    private List<String> excludeUids = new ArrayList<>();

    public Predicate search() {
        BooleanBuilder builder = new BooleanBuilder();
        QComment comment = QComment.comment;

        if (StringUtils.hasText(searchType) && StringUtils.hasText(searchValue)) {
            switch (searchType) {
                case "contents":
                    builder.and(comment.contents.contains(searchValue));
                    break;
                case "writer":
                    builder.and(comment.writer.contains(searchValue));
                default:
                    break;
            }
        }

        if (StringUtils.hasText(postUid)) builder.and(comment.postUid.eq(postUid));
        if (!excludeUserUids.isEmpty()) builder.and(comment.userUid.isNull().or(comment.userUid.notIn(excludeUserUids)));
        if (!excludeUids.isEmpty()) builder.and(comment.uid.notIn(excludeUids));
        
        return builder;
    }
}
