package com.ttwijang.cms.api.user.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ttwijang.cms.entity.WithdrawHistory;

@Repository
public interface WithdrawHistoryRepository extends JpaRepository<WithdrawHistory, Integer> {
}
