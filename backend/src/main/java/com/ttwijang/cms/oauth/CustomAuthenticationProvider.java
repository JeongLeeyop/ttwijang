package com.ttwijang.cms.oauth;


import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.servlet.http.HttpServletRequest;
import javax.transaction.Transactional;

import org.json.JSONObject;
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
import com.ttwijang.cms.oauth.soical.apple.AppleUser;
import com.ttwijang.cms.oauth.soical.kakao.KakaoApi;
import com.ttwijang.cms.oauth.soical.kakao.KakaoUser;
import com.ttwijang.cms.oauth.soical.naver.NaverApi;
import com.ttwijang.cms.oauth.soical.naver.NaverUser;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class CustomAuthenticationProvider implements AuthenticationProvider {
    @Autowired
    private KakaoApi kakaoClient;
    
    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NaverApi naverApi;

    @Autowired
    private AppleApi appleApi;
    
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

        User user = userRepository.findByUserId(username).orElseThrow(() -> new UsernameNotFoundException(username));
        if (user.isWithdrawStatus()) throw new DisabledException("탈퇴한 계정입니다.");

        if (StringUtils.hasText(user.getProviderId()) && StringUtils.hasText(user.getProvider().toString())) {
            throw new BadCredentialsException("잘못된 접근입니다.");
        }
        
        if (details.get("provider_token") == null) {
            if (!this.passwordEncoder.matches(password, user.getUserPassword())) {
                loginAttemptService.loginFailed(ip);
                throw new BadCredentialsException("패스워드가 일치하지않습니다.");
            }
        }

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
                String[] check = access_token.split("\\.");
                Base64.Decoder decoder = Base64.getDecoder();
                String payload = new String(decoder.decode(check[1]));
                JSONObject jsonObject = new JSONObject(payload);

                Map<String, Object> map = null;
                try {
                    map = objectMapper.readValue(jsonObject.toString(), Map.class);
                } catch (Exception e) {
                    throw new BadRequestException(BadRequest.NOT_VALID_ID_TOKEN);
                }
                return new AppleUser(map);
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

        // 같은 email로 이미 가입된 일반 계정이 있으면 소셜 정보를 연결
        Optional<User> existingByEmail = userRepository.findByEmail(email);
        if (existingByEmail.isPresent()) {
            User existing = existingByEmail.get();
            existing.setProvider(userInfo.getSocialType());
            existing.setProviderId(userInfo.getId());
            return userRepository.save(existing);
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
