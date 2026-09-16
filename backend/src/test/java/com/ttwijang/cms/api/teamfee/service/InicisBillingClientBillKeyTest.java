package com.ttwijang.cms.api.teamfee.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 빌키 복호화 검증.
 *
 * 문서에 복호화 방식이 없고 공식 데모도 복호화 없이 출력해서, 2026-09-16에 실제로 발급받은
 * 암호문으로 후보를 대입해 방식을 확정했다(AES-256/CBC, key=INILite Key 원문, IV=0).
 * 복호화 전에는 청구가 [1195] "빌링 미등록 거래"로 실패했으므로, 여기가 깨지면 정기결제 전체가
 * 죽는다. 아래 암호문/기대값은 실거래에서 나온 값 그대로다.
 */
class InicisBillingClientBillKeyTest {

    /** 테스트 MID(INIBillTst)로 카드 등록해서 실제로 받은 billkey (URL 디코드된 상태) */
    private static final String ENCRYPTED =
            "VZ5rYqpj8XncQk4TvlpbUoI3pVZnRTdHVR73LsE5HowjEl/Z1PmLu8Cmzi3KspUc";
    private static final String EXPECTED = "8f8c1f1846340817aa51eb3d01faf489d55eadae";

    /** demo/테스트 정보.txt 의 INIBillTst INILite key */
    private static final String TEST_INILITE_KEY = "b09LVzhuTGZVaEY1WmJoQnZzdXpRdz09";

    private InicisBillingClient client;

    @BeforeEach
    void setUp() {
        client = new InicisBillingClient();
        ReflectionTestUtils.setField(client, "testMode", true);
        ReflectionTestUtils.setField(client, "testIniliteKey", TEST_INILITE_KEY);
    }

    @Test
    @DisplayName("이니시스가 준 암호문을 40자 빌키로 복호화한다")
    void decryptsBillKey() {
        assertThat(client.normalizeBillKey(ENCRYPTED)).isEqualTo(EXPECTED);
    }

    @Test
    @DisplayName("URL 인코딩된 채로 와도 디코드 후 복호화한다")
    void decodesUrlEncodedValueFirst() {
        String urlEncoded = URLEncoder.encode(ENCRYPTED, StandardCharsets.UTF_8);
        assertThat(urlEncoded).contains("%2F"); // '/'가 실제로 인코딩됐는지 확인
        assertThat(client.normalizeBillKey(urlEncoded)).isEqualTo(EXPECTED);
    }

    /**
     * 암호문에 '+'가 들어있는 경우. 서블릿이 이미 디코드해 준 값을 또 URL 디코드하면 '+'가 공백이
     * 되어 `Illegal base64 character 20`으로 죽는다 — 2026-09-16에 실제로 터진 버그.
     * '+'가 없는 빌키에서는 재현되지 않아서 눈에 잘 안 띈다.
     */
    private static final String ENCRYPTED_WITH_PLUS =
            "VZ5rYqpj8XncQk4TvlpbUoI3pVZnRTdHVR73LsE5HowUy9wV0gEf+IIeCi9GFIeu";
    private static final String EXPECTED_FOR_PLUS = "8f8c1f1846340817aa51eb3d01faf489d55eadb2";

    @Test
    @DisplayName("'+'가 들어간 암호문을 이중 디코딩으로 깨뜨리지 않는다")
    void doesNotCorruptPlusInBase64() {
        assertThat(ENCRYPTED_WITH_PLUS).contains("+");
        assertThat(client.normalizeBillKey(ENCRYPTED_WITH_PLUS)).isEqualTo(EXPECTED_FOR_PLUS);
    }

    @Test
    @DisplayName("'+'가 이미 공백으로 깨진 채 와도 복구한다")
    void repairsPlusAlreadyMangledToSpace() {
        String mangled = ENCRYPTED_WITH_PLUS.replace('+', ' ');
        assertThat(client.normalizeBillKey(mangled)).isEqualTo(EXPECTED_FOR_PLUS);
    }

    @Test
    @DisplayName("이미 평문 빌키면 복호화하지 않고 그대로 쓴다")
    void passesThroughPlainBillKey() {
        assertThat(client.normalizeBillKey(EXPECTED)).isEqualTo(EXPECTED);
    }

    @Test
    @DisplayName("복호화에 실패하면 쓰레기 값을 저장하지 않고 예외를 던진다")
    void failsLoudlyInsteadOfStoringGarbage() {
        // 잘못된 키로 복호화하면 형식 검사에 걸려야 함 — 조용히 저장되면 이후 청구가 전부 [1195]로 죽는다
        ReflectionTestUtils.setField(client, "testIniliteKey", "0000000000000000000000000000000X");

        assertThatThrownBy(() -> client.normalizeBillKey(ENCRYPTED))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("빌키 복호화");
    }

    @Test
    @DisplayName("빌키가 아예 없으면 예외를 던진다")
    void rejectsMissingBillKey() {
        assertThatThrownBy(() -> client.normalizeBillKey(null))
                .isInstanceOf(IllegalStateException.class);
    }
}
