package com.ttwijang.cms.api.settlement.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ttwijang.cms.entity.TeamPayoutAccount;

public interface TeamPayoutAccountRepository extends JpaRepository<TeamPayoutAccount, Long> {

    Optional<TeamPayoutAccount> findByTeamUid(String teamUid);

    List<TeamPayoutAccount> findByTeamUidIn(Collection<String> teamUids);
}
