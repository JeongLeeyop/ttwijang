package com.ttwijang.cms.api.user.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.user.dto.UserFcmToken;
import com.ttwijang.cms.api.user.dto.UserFcmTokenDto;
import com.ttwijang.cms.api.user.exception.UserFcmNotFoundException;
import com.ttwijang.cms.api.user.exception.UserNotFoundException;
import com.ttwijang.cms.api.user.repository.UserFcmTokenRepository;
import com.ttwijang.cms.entity.User;
import com.ttwijang.cms.oauth.SinghaUser;

import lombok.AllArgsConstructor;

public interface UserFcmTokenService {
    void saveUserFcmToken(UserFcmTokenDto.Save saveDto, SinghaUser authUser);
    void deleteUserFcmToken(String token, SinghaUser authUser);
}

@Service
@AllArgsConstructor
class UserFcmTokenServiceImpl implements UserFcmTokenService {
    private final UserFcmTokenRepository userFcmTokenRepository;

    @Override
    public void saveUserFcmToken(UserFcmTokenDto.Save saveDto, SinghaUser authUser) {
        // if (authUser == null || authUser.getUser() == null) throw new UserNotFoundException();
        Optional<UserFcmToken> optional = userFcmTokenRepository.findById(authUser.getUser().getUid());
        if (optional.isEmpty()) {
            UserFcmToken entity = new UserFcmToken();
            entity.setToken(saveDto.getToken());
            entity.setUserUid(authUser.getUser().getUid());
            userFcmTokenRepository.save(entity);
        } else {
            UserFcmToken entity = optional.get();
            entity.setToken(saveDto.getToken());
            // entity.setUserUid(authUser.getUser().getUid());
            userFcmTokenRepository.save(entity);
        }
    }

    // @Modifying 쿼리라 트랜잭션 없이 호출하면 TransactionRequiredException(500) — 로그아웃해도 토큰이 남아 푸시가 계속 가던 원인
    @Override
    @Transactional
    public void deleteUserFcmToken(String token, SinghaUser authUser) {
        if (authUser == null || authUser.getUser() == null) throw new UserNotFoundException();
        userFcmTokenRepository.deleteByTokenAndUserUid(token, authUser.getUser().getUid());
    }
}
