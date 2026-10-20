package com.ttwijang.cms.api.report.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ttwijang.cms.entity.UserBlock;

public interface UserBlockRepository extends JpaRepository<UserBlock, String> {

    Optional<UserBlock> findByBlockerUidAndBlockedUid(String blockerUid, String blockedUid);

    List<UserBlock> findByBlockerUidOrderByCreateDateDesc(String blockerUid);

    @Query("SELECT b.blockedUid FROM UserBlock b WHERE b.blockerUid = :blockerUid")
    List<String> findBlockedUids(@Param("blockerUid") String blockerUid);
}
