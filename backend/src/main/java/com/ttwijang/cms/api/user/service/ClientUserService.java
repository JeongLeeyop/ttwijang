package com.ttwijang.cms.api.user.service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import javax.transaction.Transactional;

import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.common.OAuth2AccessToken;
import org.springframework.security.oauth2.provider.token.TokenStore;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import com.ttwijang.cms.api.cash.service.CashService;
import com.ttwijang.cms.api.comment.repository.CommentRepository;
import com.ttwijang.cms.api.post.repository.PostRepository;
import com.ttwijang.cms.api.team.service.TeamService;
import com.ttwijang.cms.api.user.dto.ClientUserDto;
import com.ttwijang.cms.api.user.dto.mapper.ClientUserMapper;
import com.ttwijang.cms.api.user.repository.UserFcmTokenRepository;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.api.user.repository.UserRoleRepository;
import com.ttwijang.cms.api.user.repository.WithdrawHistoryRepository;
import com.ttwijang.cms.common.exception.BadRequestException;
import com.ttwijang.cms.common.exception.NotFoundException;
import com.ttwijang.cms.common.exception.code.BadRequest;
import com.ttwijang.cms.common.exception.code.NotFound;
import com.ttwijang.cms.entity.User;
import com.ttwijang.cms.entity.UserRole;
import com.ttwijang.cms.entity.WithdrawHistory;
import com.ttwijang.cms.oauth.SinghaUser;
import com.ttwijang.cms.oauth.soical.SocialType;
import com.ttwijang.cms.service.SmsService;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

public interface ClientUserService {
void join(ClientUserDto.join dto);

    ClientUserDto.info info(SinghaUser authUser);

    void updateInfo(ClientUserDto.update updateDto, SinghaUser authUser);
    
	void withdraw(ClientUserDto.withdraw dto, SinghaUser authUser);

	void withdrawByAppleAccountDelete(String appleSub);

	/** 관리자 탈퇴 처리 — 회원 탈퇴와 같은 익명화 흐름(행 삭제 금지) */
	void withdrawByAdmin(String userUid);

	void logoutByAppleConsentRevoked(String appleSub);

	Map<String, String> findLatLon(String address);

	boolean checkPhoneNumberDuplicate(String phoneNumber);

	String findEmailByPhoneNumber(String phoneNumber);

	String requestPasswordReset(String email, String phoneNumber);

	boolean resetPassword(String resetToken, String newPassword);

	void completeSocialProfile(ClientUserDto.completeSocialProfile dto, SinghaUser authUser);
}

@Slf4j
@Service
@AllArgsConstructor
class ClientUserServiceImpl implements ClientUserService {
    private final UserRepository userRepository;
    
	private final UserRoleRepository userRoleRepository;

	private final TokenStore tokenStore;

	private final PostRepository postRepository;

	private final CommentRepository commentRepository;
	
	private final UserFcmTokenRepository userFcmTokenRepository;

	private final WithdrawHistoryRepository withdrawHistoryRepository;

	private final TeamService teamService;

	private final CashService cashService;

	private final SmsService smsService;

	// 임시 비밀번호 재설정 토큰 저장소 (실제 운영환경에서는 Redis 등 사용 권장)
	private final Map<String, PasswordResetToken> resetTokenStore = new java.util.concurrent.ConcurrentHashMap<>();

	// 비밀번호 재설정 토큰 내부 클래스
	private static class PasswordResetToken {
		private final String email;
		private final String phoneNumber;
		private final long expirationTime;

		public PasswordResetToken(String email, String phoneNumber) {
			this.email = email;
			this.phoneNumber = phoneNumber;
			this.expirationTime = System.currentTimeMillis() + (30 * 60 * 1000); // 30분 유효
		}

		public boolean isExpired() {
			return System.currentTimeMillis() > expirationTime;
		}

		public String getEmail() {
			return email;
		}

		public String getPhoneNumber() {
			return phoneNumber;
		}
	}

	@Transactional
	@Override
	public void join(ClientUserDto.join dto) {
		// 이메일 중복 체크
		if (userRepository.findByEmail(dto.getEmail()).isPresent()) {
			throw new BadRequestException(BadRequest.DUPLICATE_EMAIL);
		}

		// 휴대폰 번호 중복 체크
		if (userRepository.existsByConcatNumber(dto.getConcatNumber())) {
			throw new BadRequestException(BadRequest.DUPLICATE_PHONE_NUMBER);
		}

		// 서버에서 SMS 인증 통과 여부 확인(2026-12-04) — 예전엔 화면만 확인해서 API 직접 호출로 인증 없이 가입할 수 있었다
		smsService.assertVerified(dto.getConcatNumber());

		// 새로운 User 엔티티 생성
		User user = new User();
		user.setUserId(dto.getEmail());
		user.setEmail(dto.getEmail());
		user.setUserPassword(dto.getPassword());
		user.setEnabled(true);
		user.setNotLocked(true);
		user.setJoinStatus(true);
		user.setPoint(0);

		// DTO에서 데이터 매핑
		user.setActualName(dto.getActualName());
		user.setConcatNumber(dto.getConcatNumber());
		user.setBirth(dto.getBirth());
		user.setGender(dto.getGender());
		user.setMarketingStatus(dto.isMarketingStatus());

		// 주소 정보
		if (dto.getPostCode() != null) user.setPostCode(dto.getPostCode());
		if (dto.getAddress() != null) {
			user.setAddress(dto.getAddress());
			// 주소가 있을 경우에만 좌표 조회 — 카카오 API 실패(null 반환·통신 오류)로 가입 자체가 실패하지 않게 한다
			try {
				Map<String, String> map = this.findLatLon(dto.getAddress());
				if (map != null && map.containsKey("Lat")) user.setLat(map.get("Lat"));
				if (map != null && map.containsKey("Lon")) user.setLon(map.get("Lon"));
			} catch (Exception e) {
				log.warn("가입 주소 좌표 조회 실패 — 좌표 없이 가입 진행: {}", e.getMessage());
			}
		}
		if (dto.getAddressDetail() != null) user.setAddressDetail(dto.getAddressDetail());
		
		userRepository.save(user);

		// 사용자 권한 추가
		UserRole userRole = new UserRole();
		userRole.setUserUid(user.getUid());
		userRole.setRoleCode("ROLE_USER");
		userRoleRepository.save(userRole);

		smsService.consumeVerified(dto.getConcatNumber());
	}

	@Transactional
	@Override
	public ClientUserDto.info info(SinghaUser authUser) {
		User user = userRepository.findById(authUser.getUser().getUid()).orElseThrow(() -> new NotFoundException(NotFound.USER));
		return ClientUserMapper.INSTANCE.entityToInfoDto(user);
	}

	@Transactional
	@Override
	public void updateInfo(ClientUserDto.update updateDto, SinghaUser authUser) {
		User user = userRepository.findById(authUser.getUser().getUid()).orElseThrow(() -> new NotFoundException(NotFound.USER));

		// 보낸 항목만 바꾼다(2026-12-04). 예전엔 MapStruct가 DTO 전체를 덮어써서, 프로필 수정 화면이 보내지 않는
		// 주소·좌표는 null로, 마케팅 동의는 false로 지워졌고, point는 사용자가 임의 값으로 바꿀 수 있었다.
		// email/userId/비밀번호/point는 이 API로 바꾸지 않는다.
		if (updateDto.getActualName() != null) user.setActualName(updateDto.getActualName());
		if (updateDto.getBirth() != null) user.setBirth(updateDto.getBirth());
		if (updateDto.getGender() != null) user.setGender(updateDto.getGender());
		if (updateDto.getProfileImageUrl() != null) user.setProfileImageUrl(updateDto.getProfileImageUrl());
		if (updateDto.getMarketingStatus() != null) user.setMarketingStatus(updateDto.getMarketingStatus());

		// 휴대폰 번호 변경은 새 번호의 SMS 인증 + 중복 확인 필수 — 예전엔 아무 번호(남의 번호 포함)로 바꿀 수 있어
		// 그 번호로 아이디 찾기·비밀번호 재설정 대상이 바뀌었다
		// 하이픈 유무 차이만으로 "번호 변경"이 되어 매번 재인증을 요구하지 않도록 숫자만 비교·저장
		String newPhone = updateDto.getConcatNumber() == null ? null : updateDto.getConcatNumber().replaceAll("-", "").trim();
		String curPhone = user.getConcatNumber() == null ? null : user.getConcatNumber().replaceAll("-", "");
		boolean phoneChanged = newPhone != null && !newPhone.isEmpty() && !newPhone.equals(curPhone);
		if (phoneChanged) {
			if (userRepository.existsByConcatNumber(newPhone)) {
				throw new BadRequestException(BadRequest.DUPLICATE_PHONE_NUMBER);
			}
			smsService.assertVerified(newPhone);
			user.setConcatNumber(newPhone);
		}

		boolean addressChanged = updateDto.getAddress() != null && !updateDto.getAddress().equals(user.getAddress());
		if (updateDto.getPostCode() != null) user.setPostCode(updateDto.getPostCode());
		if (updateDto.getAddress() != null) user.setAddress(updateDto.getAddress());
		if (updateDto.getAddressDetail() != null) user.setAddressDetail(updateDto.getAddressDetail());

		user.setJoinStatus(true);

		if (addressChanged && !user.getAddress().isEmpty()) {
			try {
				Map<String, String> map = this.findLatLon(user.getAddress());
				if (map != null && map.containsKey("Lat")) user.setLat(map.get("Lat"));
				if (map != null && map.containsKey("Lon")) user.setLon(map.get("Lon"));
			} catch (Exception ignored) {
				// Kakao API 호출 실패 시 위경도 업데이트 건너뜀
			}
		}

		userRepository.save(user);
		if (phoneChanged) smsService.consumeVerified(newPhone);
	}

	/**
	 * 회원 탈퇴 — user 행은 남기고 개인정보만 지우는 익명화 방식.
	 * user를 참조하는 테이블(캐시·매치·결제·정산 등)이 많아 실제 삭제하면 FK 오류/고아 데이터가 생기고,
	 * 결제 기록 5년 보관 의무(전자상거래법)와도 충돌하기 때문. 다른 테이블의 기록은 그대로 두고
	 * 화면에는 익명화된 이름("탈퇴한 회원")으로 표시된다.
	 */
	@Transactional
	@Override
	public void withdraw(ClientUserDto.withdraw dto, SinghaUser authUser) {
		User user = userRepository.findById(authUser.getUser().getUid()).orElseThrow(() -> new NotFoundException(NotFound.USER));
		withdrawUser(user, dto.getReason());
	}

	/**
	 * Apple 서버 알림(account-delete) — 사용자가 Apple 계정을 영구 삭제하면 자동 탈퇴.
	 * 팀 운영자는 자동 탈퇴 불가(운영자 없는 팀 방지) → 로그만 남기고 건너뜀. 관리자가 수동 처리.
	 */
	@Transactional
	@Override
	public void withdrawByAppleAccountDelete(String appleSub) {
		Optional<User> optional = userRepository.findByProviderAndProviderId(SocialType.APPLE, appleSub);
		if (!optional.isPresent() || optional.get().isWithdrawStatus()) return;
		User user = optional.get();
		try {
			teamService.assertCanWithdraw(user.getUid());
		} catch (IllegalArgumentException e) {
			log.warn("[Apple account-delete] 팀 운영자라 자동 탈퇴 건너뜀 — 관리자 확인 필요. userUid={}", user.getUid());
			revokeTokens(user.getUserId());
			return;
		}
		withdrawUser(user, "Apple 계정 삭제");
	}

	@Transactional
	@Override
	public void withdrawByAdmin(String userUid) {
		User user = userRepository.findById(userUid).orElseThrow(() -> new NotFoundException(NotFound.USER));
		if (user.isWithdrawStatus()) throw new IllegalArgumentException("이미 탈퇴한 회원입니다.");
		withdrawUser(user, "관리자 탈퇴 처리");
	}

	/** Apple 서버 알림(consent-revoked) — 앱 연결 해제는 로그아웃으로 처리(재로그인 시 같은 계정으로 복귀) */
	@Override
	public void logoutByAppleConsentRevoked(String appleSub) {
		userRepository.findByProviderAndProviderId(SocialType.APPLE, appleSub)
			.ifPresent(user -> revokeTokens(user.getUserId()));
	}

	private void revokeTokens(String userId) {
		Collection<OAuth2AccessToken> tokens = tokenStore.findTokensByClientIdAndUserName("singha_oauth", userId);
		for (OAuth2AccessToken token : tokens) {
			if (token.getRefreshToken() != null) {
				tokenStore.removeRefreshToken(token.getRefreshToken());
			}
			tokenStore.removeAccessToken(token);
		}
	}

	private void withdrawUser(User user, String reason) {
		String userUid = user.getUid();
		String originalUserId = user.getUserId();

		// 팀 운영자는 위임 후에만 탈퇴 가능 — 운영자 없는 팀이 남지 않도록
		teamService.assertCanWithdraw(userUid);

		teamService.removeAllMembershipsOnWithdraw(userUid);
		cashService.forfeitOnWithdraw(userUid);

		userRoleRepository.deleteByUserUid(userUid);
		userFcmTokenRepository.deleteByUserUid(userUid);
		commentRepository.deleteOnPostsOfWithdrawUser(userUid); // 먼저 — 남은 댓글이 지워진 글을 가리키면 댓글 작성이 500(2026-12-06)
		postRepository.deleteWithdrawUser(userUid);

		// 이름·아이디 등 개인정보는 남기지 않음(탈퇴 후 개인정보 파기) — uid와 사유만 기록
		WithdrawHistory withdrawHistory = new WithdrawHistory();
		withdrawHistory.setUserUid(userUid);
		withdrawHistory.setReason(reason);
		withdrawHistoryRepository.save(withdrawHistory);

		revokeTokens(originalUserId);

		// provider/providerId를 비워 같은 소셜 계정으로 다시 로그인하면 새 회원으로 가입되게 함
		user.setActualName("탈퇴한 회원");
		user.setUserId("withdrawn_" + userUid);
		user.setUserPassword("WITHDRAWN-" + UUID.randomUUID());
		// user.email은 NOT NULL + UNIQUE라 null 불가 — 실제 메일이 아닌 고유 자리표시 값으로 대체
		user.setEmail("withdrawn_" + userUid + "@withdrawn.invalid");
		user.setConcatNumber(null);
		user.setProvider(null);
		user.setProviderId(null);
		user.setBirth(null);
		user.setGender(null);
		user.setPostCode(null);
		user.setAddress(null);
		user.setAddressDetail(null);
		user.setLat(null);
		user.setLon(null);
		user.setProfileImageUrl(null);
		user.setMarketingStatus(false);
		user.setEnabled(false);
		user.setWithdrawStatus(true);
		userRepository.save(user);
	}

    @Override
    public Map<String, String> findLatLon(String address) {
        final String HOST = "http://dapi.kakao.com";
        URI targetUrl = UriComponentsBuilder.fromUriString(HOST+"/v2/local/search/address.json")
            .queryParam("query", address)
            .queryParam("page", "1")
            .queryParam("size", "10")
            .build()
            .encode(StandardCharsets.UTF_8).toUri();
        RestTemplate template = new RestTemplate();
        
        HttpHeaders headers  = new HttpHeaders();
        headers.add("Authorization", "KakaoAK ce5081b76da6325966891111d1231612");
        HttpEntity<String> entity = new HttpEntity<>(headers); 
        
        ParameterizedTypeReference<String> responseType = new ParameterizedTypeReference<String>() {};
        
        ResponseEntity<String> response = template.exchange(targetUrl, HttpMethod.GET, entity, responseType);
        String responseBody = response.getBody();
        try {
            JSONObject jsonObject = new JSONObject(responseBody);
            JSONArray jsonArray = jsonObject.getJSONArray("documents");
           
			Map<String, String> map = new HashMap<String, String>();
			if (jsonArray.length() > 0) {
                JSONObject addressData = jsonArray.getJSONObject(0);
                if (addressData.has("y")) map.put("Lat",addressData.getString("y"));
                if (addressData.has("x")) map.put("Lon",addressData.getString("x"));
            }
			return map;
        } catch (Exception e) {
			e.printStackTrace();
        }
		return null;
    }

	@Override
	public boolean checkPhoneNumberDuplicate(String phoneNumber) {
		return userRepository.existsByConcatNumber(phoneNumber);
	}

	@Override
	public String findEmailByPhoneNumber(String phoneNumber) {
		// 그 번호의 SMS 인증을 통과한 사람에게만 이메일을 알려준다(2026-12-04) — 예전엔 번호만 알면 누구나 조회 가능했다
		smsService.assertVerified(phoneNumber);
		User user = userRepository.findByConcatNumber(phoneNumber)
			.orElseThrow(() -> new NotFoundException("해당 휴대폰 번호로 가입된 계정을 찾을 수 없습니다."));
		return user.getEmail();
	}

	@Override
	public String requestPasswordReset(String email, String phoneNumber) {
		// 이메일과 휴대폰 번호로 사용자 조회
		User user = userRepository.findByEmail(email)
			.orElseThrow(() -> new NotFoundException("해당 이메일로 가입된 계정을 찾을 수 없습니다."));

		// 휴대폰 번호 일치 여부 확인 (소셜 가입자 등 번호가 없는 계정 NPE 방지)
		if (user.getConcatNumber() == null || !user.getConcatNumber().equals(phoneNumber)) {
			throw new BadRequestException(BadRequest.PASSWORD_RESET_MISMATCH);
		}
		// 서버에서 SMS 인증 확인(2026-12-04) — 예전엔 이메일+번호만 알면 인증 없이 재설정 토큰을 받아 남의 비밀번호를 바꿀 수 있었다
		smsService.assertVerified(phoneNumber);
		smsService.consumeVerified(phoneNumber);

		// 재설정 토큰 생성 (UUID 사용)
		String resetToken = java.util.UUID.randomUUID().toString();
		resetTokenStore.put(resetToken, new PasswordResetToken(email, phoneNumber));

		return resetToken;
	}

	@Transactional
	@Override
	public void completeSocialProfile(ClientUserDto.completeSocialProfile dto, SinghaUser authUser) {
		User user = userRepository.findById(authUser.getUser().getUid())
			.orElseThrow(() -> new NotFoundException(NotFound.USER));

		if (user.isJoinStatus()) {
			throw new IllegalStateException("이미 회원가입이 완료된 계정입니다.");
		}

		if (userRepository.existsByConcatNumber(dto.getConcatNumber())) {
			throw new BadRequestException(BadRequest.DUPLICATE_PHONE_NUMBER);
		}
		smsService.assertVerified(dto.getConcatNumber());

		user.setActualName(dto.getActualName());
		user.setBirth(dto.getBirth());
		user.setGender(dto.getGender());
		user.setConcatNumber(dto.getConcatNumber());
		user.setMarketingStatus(dto.isMarketingStatus());
		user.setJoinStatus(true);
		userRepository.save(user);

		UserRole userRole = new UserRole();
		userRole.setUserUid(user.getUid());
		userRole.setRoleCode("ROLE_USER");
		userRoleRepository.save(userRole);
		smsService.consumeVerified(dto.getConcatNumber());
	}

	@Transactional
	@Override
	public boolean resetPassword(String resetToken, String newPassword) {
		// 토큰 검증
		PasswordResetToken tokenData = resetTokenStore.get(resetToken);
		if (tokenData == null) {
			throw new BadRequestException(BadRequest.INVALID_RESET_TOKEN);
		}

		if (tokenData.isExpired()) {
			resetTokenStore.remove(resetToken);
			throw new BadRequestException(BadRequest.EXPIRED_RESET_TOKEN);
		}

		// 사용자 조회 및 비밀번호 변경
		User user = userRepository.findByEmail(tokenData.getEmail())
			.orElseThrow(() -> new NotFoundException("사용자를 찾을 수 없습니다."));

		user.setUserPassword(newPassword);
		userRepository.save(user);

		// 사용된 토큰 삭제
		resetTokenStore.remove(resetToken);

		// 기존 토큰 무효화
		Collection<OAuth2AccessToken> tokens = tokenStore.findTokensByClientIdAndUserName("singha_oauth", user.getUserId());
		for (OAuth2AccessToken token : tokens) {
			if (token.getRefreshToken() != null) {
				tokenStore.removeRefreshToken(token.getRefreshToken());
			}
			tokenStore.removeAccessToken(token);
		}

		return true;
	}

}