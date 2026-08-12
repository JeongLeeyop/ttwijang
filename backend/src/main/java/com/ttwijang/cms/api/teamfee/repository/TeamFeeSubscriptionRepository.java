package com.ttwijang.cms.api.teamfee.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ttwijang.cms.entity.TeamFeeSubscription;

public interface TeamFeeSubscriptionRepository extends JpaRepository<TeamFeeSubscription, String> {

    Optional<TeamFeeSubscription> findByTeamUidAndUserUid(String teamUid, String userUid);

    List<TeamFeeSubscription> findByStatus(TeamFeeSubscription.SubscriptionStatus status);
}
