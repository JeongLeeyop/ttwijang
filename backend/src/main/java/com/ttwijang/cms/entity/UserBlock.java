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
 * 사용자 차단 — 차단한 사용자의 팀 게시글/댓글이 차단한 사람에게 보이지 않음(App Store 심사 1.2 대응).
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "user_block", uniqueConstraints = @UniqueConstraint(columnNames = {"blocker_uid", "blocked_uid"}))
public class UserBlock implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "uuid2")
    private String uid;

    @Column(name = "blocker_uid", nullable = false)
    private String blockerUid;

    @Column(name = "blocked_uid", nullable = false)
    private String blockedUid;

    @CreationTimestamp
    @Column(name = "create_date")
    private LocalDateTime createDate;
}
