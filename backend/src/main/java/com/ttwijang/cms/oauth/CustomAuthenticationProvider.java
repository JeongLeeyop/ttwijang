package com.ttwijang.cms.oauth;


import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.servlet.http.HttpServletRequest;
import javax.transaction.Transactional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
// import com.ttwijang.cms.api.nice.service.NiceService;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.common.exception.BadRequestException;
import com.ttwijang.cms.common.exception.code.BadRequest;
import com.ttwijang.cms.entity.User;
import com.ttwijang.cms.entity.UserRole;
import com.ttwijang.cms.oauth.soical.OAuth2UserInfo;
import com.ttwijang.cms.oauth.soical.SocialType;
import com.ttwijang.cms.oauth.soical.apple.AppleApi;
import com.ttwijang.cms.oauth.soical.apple.AppleTokenVerifier;
import com.ttwijang.cms.oauth.soical.apple.AppleUser;
import com.ttwijang.cms.oauth.soical.kakao.KakaoApi;
import com.ttwijang.cms.oauth.soical.kakao.KakaoUser;
import com.ttwijang.cms.oauth.soical.naver.NaverApi;
import com.ttwijang.cms.oauth.soical.naver.NaverUser;

import io.jsonwebtoken.JwtException;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class CustomAuthenticationProvider implements AuthenticationProvider {
    private static final int ACCOUNT_MAX_ATTEMPT = 10;

    @Autowired
    private KakaoApi kakaoClient;
    
    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NaverApi naverApi;

    @Autowired
    private AppleApi appleApi;

    @Autowired
    private AppleTokenVerifier appleTokenVerifier;
    
    // @Autowired
    // private NiceService niceService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private HttpServletRequest request;

    @Autowired
	private ObjectMapper objectMapper;

    @Transactional
    @Override
    public Authentication authenticate(Authentication authentication) {
        HashMap<String, Object> details = (HashMap<String, Object>) authentication.getDetails();
        
        String ip = getClientIP();
        if (loginAttemptService.isBlocked(ip)) throw new BadCredentialsException("로그인 5회 이상 실패로 1시간동안 로그인이 차단됩니다.");
        if (details.get("provider_token") != null) {
            OAuth2UserInfo userInfo = getUserInfo(details.get("provider_token"));
            
            SocialType provider = userInfo.getSocialType();
            String providerId = userInfo.getId();
            Optional<User> optional = userRepository.findByProviderAndProviderId(provider, providerId);
            User user = null;
            if (optional.isEmpty()) {
                user = registerUser(userInfo);
            } else {
                user = optional.get();
            }
            // 탈퇴 시 providerId를 비우므로 정상적으론 조회되지 않음 — 익명화 누락 대비 이중 방어
            if (user.isWithdrawStatus()) throw new DisabledException("탈퇴한 계정입니다.");
            // 관리자가 비활성화한 계정 — 예전엔 enabled를 확인하지 않아 비활성화해도 로그인됐다(2026-12-04)
            if (!user.isEnabled()) throw new DisabledException("이용이 제한된 계정입니다.");
            
            List<GrantedAuthority> authorities = AuthorityUtils.createAuthorityList("ROLE_USER");
            return new UsernamePasswordAuthenticationToken(new SinghaUser(user, authorities), provider.toString() + providerId, authorities);
            // return new AnonymousAuthenticationToken(userInfo.getId(), userInfo, AuthorityUtils.createAuthorityList("ROLE_USER"));
            /*
            return new OAuth2AuthenticationToken(
                userInfo, AuthorityUtils.createAuthorityList("ROLE_USER"), userInfo.getId()
            );
            */
        }

        String username = authentication.getName();
        String password = (String) authentication.getCredentials();

        // 계정별 실패 제한(2026-12-04) — IP 기준 제한은 X-Forwarded-For 헤더를 바꿔 보내면 우회돼 비밀번호 무차별 대입이 가능했다
        String accountKey = "account:" + username;
        if (loginAttemptService.isBlocked(accountKey, ACCOUNT_MAX_ATTEMPT)) {
            throw new BadCredentialsException("로그인 실패가 반복되어 1시간 동안 이 계정의 로그인이 제한됩니다.");
        }

        User user = userRepository.findByUserId(username).orElseThrow(() -> new UsernameNotFoundException(username));
        if (user.isWithdrawStatus()) throw new DisabledException("탈퇴한 계정입니다.");
        if (!user.isEnabled()) throw new DisabledException("이용이 제한된 계정입니다.");

        if (StringUtils.hasText(user.getProviderId()) && StringUtils.hasText(user.getProvider().toString())) {
            throw new BadCredentialsException("잘못된 접근입니다.");
        }
        
        if (details.get("provider_token") == null) {
            if (!this.passwordEncoder.matches(password, user.getUserPassword())) {
                loginAttemptService.loginFailed(ip);
                loginAttemptService.loginFailed(accountKey);
                throw new BadCredentialsException("패스워드가 일치하지않습니다.");
            }
        }
        loginAttemptService.loginSucceeded(accountKey);

		List<GrantedAuthority> authorities = new ArrayList<>();

		List<UserRole> roles = user.getRoles();
		roles.forEach(r -> authorities.add(new SimpleGrantedAuthority(r.getRole().getRoleCode())));

        return new UsernamePasswordAuthenticationToken(new SinghaUser(user, authorities), password, authorities);
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private String getClientIP() {
        final String xfHeader = request.getHeader("X-Forwarded-For");
        if (xfHeader != null) {
            return xfHeader.split(",")[0];
        }
        return request.getRemoteAddr();
    }

    private OAuth2UserInfo getUserInfo(final Object extractorToken) {
        String convert_str = extractorToken.toString();
        String[] xHeader = convert_str.split(" ");
        String provider = xHeader[0];
        String accessToken = xHeader[1];
        SocialType type = SocialType.valueOf(provider.trim().toUpperCase());

        if (xHeader.length == 2) {
            String access_token = xHeader[1];

            if (type == SocialType.KAKAO) {
                ResponseEntity<HashMap<String, Object>> response = kakaoClient.me(accessToken);
                if (response.hasBody()) {
                    assert response.getBody() != null;
                    return new KakaoUser(response.getBody());
                }
            }

            if (type == SocialType.NAVER) {
                ResponseEntity<HashMap<String, Object>> response = naverApi.me(access_token);
                if (response.hasBody()) {
                    assert response.getBody() != null;
                    return new NaverUser(response.getBody());
                }
            }
            
            if (type == SocialType.APPLE) {
                // Apple 공개키로 서명·iss·aud·exp 검증 — 디코드만 하면 위조 토큰으로 타인 계정 로그인 가능
                try {
                    return new AppleUser(new HashMap<>(appleTokenVerifier.verify(access_token)));
                } catch (JwtException | IllegalArgumentException e) {
                    throw new BadRequestException(BadRequest.NOT_VALID_ID_TOKEN);
                }
            }

            if (xHeader[0].equalsIgnoreCase(SocialType.NICE.toString())) {
                // return niceService.getInfo(access_token);
                return null;
            }
        }
        return null;
    }

    private User registerUser(OAuth2UserInfo userInfo) {
        // 소셜에서 제공하는 email 사용, 없으면 고유 플레이스홀더 생성
        String email = userInfo.getEmail();
        if (email == null || email.isBlank()) {
            email = userInfo.getSocialType().toString().toLowerCase()
                + "_" + userInfo.getId() + "@social.ttwijang.co.kr";
        }

        // 같은 email의 기존 계정에 자동 연결하지 않는다(2026-12-04). 소셜 계정 이메일은 본인 확인이 안 된 값일 수 있어
        // (카카오 등은 미인증 이메일 등록 가능) 남의 이메일을 넣은 소셜 계정으로 로그인하면 그 사람 계정이 탈취됐고,
        // 연결된 원래 계정은 비밀번호 로그인까지 막혔다("잘못된 접근입니다"). 이메일이 겹치면 별도 계정으로 만든다.
        if (userRepository.findByEmail(email).isPresent()) {
            email = userInfo.getSocialType().toString().toLowerCase()
                + "_" + userInfo.getId() + "@social.ttwijang.co.kr";
        }

        User user = new User();
        user.setUserId(userInfo.getSocialType().toString() + "/" + userInfo.getId());
        user.setEmail(email);
        user.setUserPassword(userInfo.getSocialType().toString() + userInfo.getId());
        user.setJoinStatus(false);
        user.setProvider(userInfo.getSocialType());
        user.setProviderId(userInfo.getId());
        user.setEnabled(true);
        user.setNotLocked(true);
        user.setPoint(0);
        user.setRoles(new ArrayList<UserRole>());
        user = userRepository.save(user);

        return user;
    }
}
