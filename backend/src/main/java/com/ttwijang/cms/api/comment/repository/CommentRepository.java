package com.ttwijang.cms.api.comment.repository;

import java.util.Optional;

import com.ttwijang.cms.entity.Comment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.querydsl.QuerydslPredicateExecutor;

public interface CommentRepository extends JpaRepository<Comment, String>, QuerydslPredicateExecutor<Comment> {
    Optional<Comment> findTopByOrderByViewOrderDesc();

    /**
     * 다음 댓글 순번용 최대 viewOrder.
     * findTopByOrderByViewOrderDesc 는 Comment 를 통째로 읽으면서 @ManyToOne Post 까지 즉시 로딩하는데,
     * 마지막 댓글의 게시글이 지워져 있으면 EntityNotFoundException 으로 모든 새 댓글이 500 이 됐다(2026-05-20 ~ 12-06).
     */
    @Query("select max(c.viewOrder) from Comment c")
    Integer findMaxViewOrder();

    /** 탈퇴로 지워지는 게시글(작성자/소유자 = uid)에 달린 댓글 — 게시글만 지우면 고아 댓글이 남는다 */
    @Modifying
    @Query("DELETE FROM Comment c WHERE c.postUid IN (SELECT p.uid FROM Post p WHERE p.userUid = ?1 OR p.ownerUid = ?1)")
    void deleteOnPostsOfWithdrawUser(String uid);
}
