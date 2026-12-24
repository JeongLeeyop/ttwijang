package com.ttwijang.cms.oauth.soical.apple;

import java.math.BigInteger;
import java.security.Key;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwsHeader;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SigningKeyResolverAdapter;

/**
 * Apple이 서명한 JWT(서버 알림 payload, id_token) 검증.
 * Apple 공개키(JWKS)로 RS256 서명 + iss + aud를 확인한다. 공개키는 kid별로 캐시하고, 모르는 kid면 다시 받아온다(키 교체 대응).
 */
@Component
public class AppleTokenVerifier {

    private static final String KEYS_URL = AppleApi.AUTH_URL + "/auth/keys";

    // iOS 앱 네이티브 로그인(번들 ID) + 웹 로그인(Services ID, client .env의 VUE_APP_APPLE_CLIENT_ID).
    // unids.ttwijang은 다른 개발자 팀(PDTCUY63XW)의 기존 Services ID — 팀이 다르면 같은 사람도 sub가 달라지므로 신규 로그인엔 쓰지 않음
    public static final List<String> AUDIENCES = Arrays.asList("kr.ttwijang.app", "kr.ttwijang.web", AppleApi.CLIENT_ID);

    private final Map<String, PublicKey> keyCache = new ConcurrentHashMap<>();

    public Claims verify(String jwt) {
        Claims claims = Jwts.parserBuilder()
                .requireIssuer(AppleApi.AUTH_URL)
                .setSigningKeyResolver(new SigningKeyResolverAdapter() {
                    @Override
                    public Key resolveSigningKey(JwsHeader header, Claims claims) {
                        return getKey(header.getKeyId());
                    }
                })
                .build()
                .parseClaimsJws(jwt)
                .getBody();
        if (!AUDIENCES.contains(claims.getAudience())) {
            throw new JwtException("aud 불일치: " + claims.getAudience());
        }
        return claims;
    }

    private PublicKey getKey(String kid) {
        PublicKey key = keyCache.get(kid);
        if (key == null) {
            refreshKeys();
            key = keyCache.get(kid);
        }
        if (key == null) throw new JwtException("Apple 공개키 없음: kid=" + kid);
        return key;
    }

    private synchronized void refreshKeys() {
        String body = new RestTemplate().getForObject(KEYS_URL, String.class);
        JSONArray keys = new JSONObject(body).getJSONArray("keys");
        for (int i = 0; i < keys.length(); i++) {
            JSONObject jwk = keys.getJSONObject(i);
            try {
                BigInteger n = new BigInteger(1, Base64.getUrlDecoder().decode(jwk.getString("n")));
                BigInteger e = new BigInteger(1, Base64.getUrlDecoder().decode(jwk.getString("e")));
                keyCache.put(jwk.getString("kid"), KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(n, e)));
            } catch (Exception ex) {
                throw new IllegalStateException("Apple 공개키 파싱 실패", ex);
            }
        }
    }
}
