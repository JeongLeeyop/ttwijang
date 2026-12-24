package com.ttwijang.cms.api.teamfee.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ttwijang.cms.entity.TeamFeeSubscription;

public interface TeamFeeSubscriptionRepository extends JpaRepository<TeamFeeSubscription, String> {

    List<TeamFeeSubscription> findByStatus(TeamFeeSubscription.SubscriptionStatus status);

    List<TeamFeeSubscription> findByUserUidAndStatus(String userUid, TeamFeeSubscription.SubscriptionStatus status);

    /**
     * teamUid+userUid당 여러 건(취소 후 재구독) 있을 수 있어 가장 최근 것만 조회.
     * findByTeamUidAndUserUid(단건)는 재구독 지원 후 결과가 여러 건이면 예외가 나므로 일부러 두지 않음 — 항상 이걸 사용할 것.
     */
    Optional<TeamFeeSubscription> findTopByTeamUidAndUserUidOrderByCreatedDateDesc(String teamUid, String userUid);
}
