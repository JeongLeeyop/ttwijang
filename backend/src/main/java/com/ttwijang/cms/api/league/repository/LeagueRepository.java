package com.ttwijang.cms.api.league.repository;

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

import com.ttwijang.cms.entity.League;

@Repository
public interface LeagueRepository extends JpaRepository<League, String>, QuerydslPredicateExecutor<League> {

    /** 행 쓰기 잠금 — 리그 참가 신청(참가비 차감) 연타·동시 신청 직렬화(2026-12-01). 잠금 순서: 리그 → 지갑 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM League l WHERE l.uid = :uid")
    Optional<League> findByUidForUpdate(@Param("uid") String uid);

    Optional<League> findByUid(String uid);

    Page<League> findByStatus(League.LeagueStatus status, Pageable pageable);

    Page<League> findByRegionSidoAndStatus(String sido, League.LeagueStatus status, Pageable pageable);

    List<League> findBySeason(String season);

    /**
     * BR-04: 지역별 리그 조회 (시/군/구 포함)
     */
    @Query("SELECT l FROM League l WHERE l.regionSido = :sido AND (:sigungu IS NULL OR l.regionSigungu = :sigungu)")
    Page<League> findByRegion(@Param("sido") String sido, @Param("sigungu") String sigungu, Pageable pageable);

    /**
     * BR-04: 지역별 리그 목록 조회 (상태 필터 포함)
     */
    @Query("SELECT l FROM League l WHERE l.regionSido = :sido AND (:sigungu IS NULL OR l.regionSigungu = :sigungu) " +
           "AND (:status IS NULL OR l.status = :status)")
    Page<League> findByRegionAndStatus(@Param("sido") String sido,
                                         @Param("sigungu") String sigungu,
                                         @Param("status") League.LeagueStatus status,
                                         Pageable pageable);

    /**
     * 시/군/구 이름으로 리그 조회 (도 필터 없이)
     */
    @Query("SELECT l FROM League l WHERE l.regionSigungu = :sigungu AND (:status IS NULL OR l.status = :status)")
    Page<League> findBySigunguAndStatus(@Param("sigungu") String sigungu,
                                         @Param("status") League.LeagueStatus status,
                                         Pageable pageable);

    /**
     * 관리자용: 시/도 이름으로 리그 전체 조회 (상태 무관)
     */
    List<League> findByRegionSidoOrderByCreatedDateDesc(String regionSido);
}
