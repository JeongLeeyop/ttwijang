package com.ttwijang.cms.api.league.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ttwijang.cms.entity.LeagueMatchScoreSubmission;

@Repository
public interface LeagueMatchScoreSubmissionRepository extends JpaRepository<LeagueMatchScoreSubmission, String> {

    List<LeagueMatchScoreSubmission> findByMatchUid(String matchUid);

    /**
     * 여러 경기의 점수 제출 내역 일괄 조회 (N+1 방지용)
     */
    List<LeagueMatchScoreSubmission> findByMatchUidIn(List<String> matchUids);

    Optional<LeagueMatchScoreSubmission> findByMatchUidAndTeamUid(String matchUid, String teamUid);

    void deleteByMatchUid(String matchUid);

    void deleteByMatchUidIn(List<String> matchUids);
}
