package com.ttwijang.cms.api.league.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.querydsl.QuerydslPredicateExecutor;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ttwijang.cms.entity.LeagueMatch;
import com.ttwijang.cms.entity.Team;

@Repository
public interface LeagueMatchRepository extends JpaRepository<LeagueMatch, String>, QuerydslPredicateExecutor<LeagueMatch> {

    Optional<LeagueMatch> findByUid(String uid);

    /**
     * 행 쓰기 잠금(2026-12-03) — 양 팀 점수 제출·관리자 결과 입력·경기 삭제를 직렬화한다.
     * 잠금이 없으면 두 팀이 동시에 제출할 때 서로의 제출을 못 봐 확정이 안 되거나, 둘 다 확정해 전적이 두 번 쌓였다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT lm FROM LeagueMatch lm WHERE lm.uid = :uid")
    Optional<LeagueMatch> findByUidForUpdate(@Param("uid") String uid);

    List<LeagueMatch> findByLeagueUid(String leagueUid);

    List<LeagueMatch> findByLeagueUidAndMatchDateBetween(String leagueUid, LocalDate startDate, LocalDate endDate);

    Page<LeagueMatch> findByLeagueUidOrderByMatchDateAscMatchTimeAsc(String leagueUid, Pageable pageable);

    @Query("SELECT lm FROM LeagueMatch lm WHERE lm.leagueUid = :leagueUid AND lm.status = 'SCHEDULED' "
            + "ORDER BY lm.matchDate ASC, lm.matchTime ASC")
    List<LeagueMatch> findScheduledByLeagueUid(@Param("leagueUid") String leagueUid, Pageable pageable);

    List<LeagueMatch> findByHomeTeamUidOrAwayTeamUid(String homeTeamUid, String awayTeamUid);

    @Query("SELECT lm FROM LeagueMatch lm WHERE lm.leagueUid = :leagueUid AND (lm.homeTeamUid = :teamUid OR lm.awayTeamUid = :teamUid)")
    List<LeagueMatch> findByLeagueUidAndTeamUid(@Param("leagueUid") String leagueUid, @Param("teamUid") String teamUid);

    List<LeagueMatch> findByMatchDate(LocalDate matchDate);

    @Query("SELECT lm FROM LeagueMatch lm WHERE lm.leagueUid = :leagueUid AND lm.status = 'COMPLETED' ORDER BY lm.matchDate DESC")
    List<LeagueMatch> findCompletedMatchesByLeagueUid(@Param("leagueUid") String leagueUid, Pageable pageable);

    /**
     * 지역별 다가오는 리그 매치 조회 — 참여 팀(홈/어웨이)의 지역 기준
     */
    @Query("SELECT DISTINCT lm FROM LeagueMatch lm "
            + "LEFT JOIN Team ht ON lm.homeTeamUid = ht.uid "
            + "LEFT JOIN Team awt ON lm.awayTeamUid = awt.uid "
            + "WHERE (ht.regionSigungu = :regionSigungu OR awt.regionSigungu = :regionSigungu) "
            + "AND lm.matchDate >= :today "
            + "AND lm.status = 'SCHEDULED' "
            + "ORDER BY lm.matchDate ASC, lm.matchTime ASC")
    List<LeagueMatch> findUpcomingByRegionSigungu(@Param("regionSigungu") String regionSigungu,
                                                  @Param("today") LocalDate today,
                                                  Pageable pageable);

    @Query("SELECT lm FROM LeagueMatch lm "
            + "WHERE lm.matchDate >= :today "
            + "AND lm.status = 'SCHEDULED' "
            + "ORDER BY lm.matchDate ASC, lm.matchTime ASC")
    List<LeagueMatch> findUpcomingAll(@Param("today") LocalDate today, Pageable pageable);

    /**
     * 경기 종료 후 스코어 미입력 리그 경기 조회 (스코어 입력 알림 스케줄러용)
     */
    @Query(value = "SELECT * FROM league_match " +
                   "WHERE score_reminder_sent = 0 " +
                   "AND status IN ('SCHEDULED', 'IN_PROGRESS') " +
                   "AND match_time IS NOT NULL " +
                   "AND duration_minutes IS NOT NULL " +
                   "AND ADDTIME(CONCAT(match_date, ' ', match_time), SEC_TO_TIME(duration_minutes * 60)) <= NOW()",
           nativeQuery = true)
    List<LeagueMatch> findMatchesNeedingScoreReminder();
}
