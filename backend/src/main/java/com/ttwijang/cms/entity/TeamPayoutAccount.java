package com.ttwijang.cms.entity;

import java.time.LocalDateTime;

import javax.persistence.*;

import org.hibernate.annotations.UpdateTimestamp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 팀별 KG이니시스 지급대행(AML) 서브몰 정보.
 * 이니시스에 서브몰로 등록(upsert)돼야 지급 요청(payreq)을 보낼 수 있다.
 * 필드 길이는 이니시스 전문 길이(byte) 기준 — manual.inicis.com/iniweb/opmall_aml.html
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "team_payout_account")
public class TeamPayoutAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String teamUid;

    /**
     * 이니시스 idMall(판매자 ID). "TW" + id 8자리(예: TW00000012) — 최초 저장 후 id로 만든다.
     * 송금결과/AML 조회 전문이 idMall을 10 byte로 정의하고 있어 10자로 맞췄다. 한 번 등록하면 바꾸지 말 것.
     */
    @Column(unique = true, length = 20)
    private String mallId;

    /** nmComp 상호명 — 기본값 팀명 */
    @Column(nullable = false, length = 50)
    private String companyName;

    /** noComp 사업자번호(선택, 숫자 10자리) */
    @Column(length = 10)
    private String businessNo;

    /** nmBoss 대표자명 */
    @Column(nullable = false, length = 30)
    private String bossName;

    /** nmRegist 예금주명 */
    @Column(nullable = false, length = 50)
    private String accountHolder;

    /** cdBank 은행코드 3자리 */
    @Column(nullable = false, length = 3)
    private String bankCode;

    /** noAcct 계좌번호(숫자만) */
    @Column(nullable = false, length = 20)
    private String accountNo;

    /** noTel 휴대전화(숫자만) */
    @Column(nullable = false, length = 20)
    private String phone;

    @Column(nullable = false, length = 60)
    private String email;

    /** bthDt 생년월일 yyyyMMdd */
    @Column(nullable = false, length = 8)
    private String birthDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RegisterStatus status;

    private String resultCode;

    private String resultMsg;

    private LocalDateTime registeredAt;

    @UpdateTimestamp
    private LocalDateTime updatedDate;

    public enum RegisterStatus {
        /** 저장만 됨 (이니시스 미등록) */
        NOT_REGISTERED,
        /** 이니시스 서브몰 등록/수정 성공 — 지급 가능 */
        REGISTERED,
        /** 이니시스 등록/수정 실패 — 지급 불가 */
        FAILED
    }
}
