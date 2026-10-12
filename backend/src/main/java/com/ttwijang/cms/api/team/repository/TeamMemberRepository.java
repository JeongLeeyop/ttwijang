package com.ttwijang.cms.api.team.repository;

import java.util.List;
import java.util.Optional;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.querydsl.QuerydslPredicateExecutor;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ttwijang.cms.entity.TeamMember;

@Repository
public interface TeamMemberRepository extends JpaRepository<TeamMember, String>, QuerydslPredicateExecutor<TeamMember> {

    Optional<TeamMember> findByTeamUidAndUserUid(String teamUid, String userUid);

    /**
     * 결제(월 회비 청구·가입비 차감) 직렬화용 행 잠금(SELECT ... FOR UPDATE).
     * (team_uid, user_uid) 유니크 인덱스라 해당 회원 row 하나만 잠긴다.
     * 같은 회원의 결제 요청이 동시에 들어와도(결과 페이지 재진입, 연타, 배치와 겹침) 하나씩 처리되게 해서
     * "이번 달 결제 이력 없음"을 둘 다 보고 이중 청구하는 경쟁 상태를 막는다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT tm FROM TeamMember tm WHERE tm.teamUid = :teamUid AND tm.userUid = :userUid")
    Optional<TeamMember> findByTeamUidAndUserUidForUpdate(
            @Param("teamUid") String teamUid, @Param("userUid") String userUid);

    List<TeamMember> findByTeamUid(String teamUid);

    List<TeamMember> findByUserUid(String userUid);

    List<TeamMember> findByTeamUidAndStatus(String teamUid, TeamMember.MemberStatus status);

    /**
     * 여러 팀의 특정 상태 멤버 일괄 조회 (N+1 방지용, user 즉시 로딩)
     */
    @EntityGraph(attributePaths = {"user"})
    List<TeamMember> findByTeamUidInAndStatus(List<String> teamUids, TeamMember.MemberStatus status);

    List<TeamMember> findByTeamUidAndStatusIn(String teamUid, java.util.List<TeamMember.MemberStatus> statuses);

    @EntityGraph(attributePaths = {"user"})
    List<TeamMember> findWithUserByTeamUidAndStatus(String teamUid, TeamMember.MemberStatus status);

    @EntityGraph(attributePaths = {"user"})
    List<TeamMember> findWithUserByTeamUidAndStatusIn(String teamUid, java.util.List<TeamMember.MemberStatus> statuses);

    boolean existsByTeamUidAndUserUid(String teamUid, String userUid);

    boolean existsByTeamUidAndUserUidAndStatus(String teamUid, String userUid, TeamMember.MemberStatus status);

    long countByTeamUidAndStatus(String teamUid, TeamMember.MemberStatus status);

    /**
     * BR-01: 사용자가 이미 다른 팀에 소속(APPROVED, PENDING, PAYMENT_PENDING, LEAVE_PENDING)되어 있는지 확인
     */
    @Query("SELECT CASE WHEN COUNT(tm) > 0 THEN true ELSE false END FROM TeamMember tm " +
           "WHERE tm.userUid = :userUid AND tm.status IN ('APPROVED', 'PENDING', 'PAYMENT_PENDING', 'LEAVE_PENDING')")
    boolean existsActiveOrPendingMembershipByUserUid(@Param("userUid") String userUid);

    /**
     * BR-01: 사용자가 승인된 팀 멤버십이 있는지 확인
     */
    boolean existsByUserUidAndStatus(String userUid, TeamMember.MemberStatus status);

    /**
     * 사용자의 현재 소속팀(승인된) 조회
     */
    @Query("SELECT tm FROM TeamMember tm JOIN FETCH tm.team WHERE tm.userUid = :userUid AND tm.status = 'APPROVED'")
    Optional<TeamMember> findApprovedMembershipByUserUid(@Param("userUid") String userUid);

    /**
     * 사용자의 현재 소속팀(APPROVED 또는 LEAVE_PENDING) 조회 — 탈퇴 신청 중에도 팀 접근 허용
     */
    @Query("SELECT tm FROM TeamMember tm JOIN FETCH tm.team WHERE tm.userUid = :userUid AND tm.status IN ('APPROVED', 'LEAVE_PENDING')")
    Optional<TeamMember> findActiveMembershipByUserUid(@Param("userUid") String userUid);

    /**
     * 사용자의 현재 팀 관계(PAYMENT_PENDING/APPROVED/LEAVE_PENDING) 조회 — 정기결제 상태 조회(마이페이지)용
     */
    @Query("SELECT tm FROM TeamMember tm JOIN FETCH tm.team WHERE tm.userUid = :userUid " +
           "AND tm.status IN ('PAYMENT_PENDING', 'APPROVED', 'LEAVE_PENDING')")
    Optional<TeamMember> findCurrentMembershipByUserUid(@Param("userUid") String userUid);

    /**
     * 사용자의 대기 중(PENDING) 가입 신청 조회
     */
    @Query("SELECT tm FROM TeamMember tm JOIN FETCH tm.team WHERE tm.userUid = :userUid AND tm.status = 'PENDING'")
    Optional<TeamMember> findPendingMembershipByUserUid(@Param("userUid") String userUid);

    /**
     * 사용자의 대기 중(PENDING 또는 PAYMENT_PENDING) 가입 신청 조회 — 본인 가입 신청 취소용
     */
    @Query("SELECT tm FROM TeamMember tm JOIN FETCH tm.team WHERE tm.userUid = :userUid " +
           "AND tm.status IN ('PENDING', 'PAYMENT_PENDING')")
    Optional<TeamMember> findPendingOrPaymentPendingMembershipByUserUid(@Param("userUid") String userUid);

    /**
     * 사용자의 현재 유효한 팀 관계(REJECTED 제외 전부) 조회 — 신청내역 '팀' 탭 현황 표시용
     */
    @Query("SELECT tm FROM TeamMember tm JOIN FETCH tm.team WHERE tm.userUid = :userUid " +
           "AND tm.status IN ('PENDING', 'PAYMENT_PENDING', 'APPROVED', 'LEAVE_PENDING')")
    Optional<TeamMember> findAnyActiveMembershipByUserUid(@Param("userUid") String userUid);

    /**
     * 팀의 특정 역할(OWNER/MANAGER) + 상태 멤버 조회 (스코어 알림 발송용)
     */
    List<TeamMember> findByTeamUidAndStatusAndRoleIn(String teamUid, TeamMember.MemberStatus status,
                                                      List<TeamMember.MemberRole> roles);

    /**
     * 여러 사용자의 승인된 팀 멤버십 일괄 조회 (N+1 방지용)
     */
    @Query("SELECT tm FROM TeamMember tm JOIN FETCH tm.team WHERE tm.userUid IN :userUids AND tm.status = 'APPROVED'")
    List<TeamMember> findApprovedMembershipsByUserUids(@Param("userUids") List<String> userUids);
}
