# Backend — 공통 규칙

## 스택

| Category | Technology | Version |
|----------|------------|---------|
| Language | Java | 11 |
| Framework | Spring Boot | 2.5.4 |
| Database | MySQL | Runtime |
| ORM | JPA + MyBatis + QueryDSL | - |
| Security | Spring Security + OAuth2 + JWT | - |
| Build | Maven | - |
| API Docs | springdoc-openapi | 1.6.15 |
| Others | Lombok, MapStruct, Firebase Admin, Apache POI | - |

## 패키지 구조

```
com.ttwijang.cms
├── api/                  # 도메인별 API
│   └── {domain}/
│       ├── controller/
│       ├── service/
│       ├── repository/
│       ├── dto/
│       │   └── mapper/   # MapStruct (일부 도메인)
│       └── exception/    # 도메인별 예외 (일부 도메인)
├── common/
│   ├── exception/        # CommonException 등
│   │   └── code/         # NotFound, BadRequest enum
│   └── search/
├── config/               # Security, JPA, Swagger 설정
├── entity/               # 공통/레거시 엔티티
├── oauth/                # 소셜 로그인 (kakao, naver, apple, nice)
└── util/
```

## 레이어 역할

- **Controller**: 요청/응답 매핑, 인증 확인. 비즈니스 로직 금지
- **Service**: 비즈니스 로직, `@Transactional` 트랜잭션 관리
- **Repository**: JPA 인터페이스. 복잡한 쿼리는 QueryDSL 또는 MyBatis
- **DTO**: Request/Response 분리. MapStruct로 Entity ↔ DTO 변환

## 예외 처리 패턴

```java
// 공통 예외 상속 구조
// CommonException extends RuntimeException (@ResponseStatus(NOT_FOUND))

// 현재 코드베이스에서 주로 사용되는 방식
throw new IllegalArgumentException("존재하지 않는 팀입니다.");

// 향후 도메인별 예외 사용 시
throw new NotFoundException(NotFound.USER.message());
```

### 공통 예외 응답 (`common/exception/GlobalExceptionHandler`, 2026-12-04)

| 예외 | 상태 | message |
|------|------|---------|
| `IllegalArgumentException` | 400 | 예외 메시지 그대로 — **사용자에게 보이는 문구로 쓸 것** |
| `IllegalStateException` | 409 | 예외 메시지 그대로 (지금 상태에서 처리 불가) |
| `@Valid` 실패 | 400 | 첫 필드의 검증 메시지 |
| JSON 깨짐·파라미터 타입 오류 | 400 | "요청 형식이 올바르지 않습니다." |
| `DataIntegrityViolationException` | 409 | 고정 안내(SQL 숨김, 로그에만) |
| 잠금 충돌 | 409 | 고정 안내 |

- 그 외(@ResponseStatus 예외, `ResponseStatusException`, `AccessDeniedException`)는 Spring 기본 처리. **모든 Exception을 잡는 핸들러를 추가하지 말 것** — `@PreAuthorize`의 401/403을 가로챈다.
- 본문은 Spring 기본 형식(timestamp·status·error·message·path) 유지 — 화면은 `data.message`만 읽는다.
- 예상 못 한 500은 앱(client)이 내부 메시지 대신 "일시적인 오류" 문구로 바꿔 보여준다 → 사용자에게 보여줄 오류는 반드시 위 예외로 던질 것.

## 코딩 컨벤션

- 조회 전용 메서드: `@Transactional(readOnly = true)`
- `@RequiredArgsConstructor` + `final` 필드로 생성자 주입
- Entity 조회 후 `orElseThrow()`로 null 처리
- soft delete: `status` 필드를 `DELETED`로 변경 (실제 삭제 X)
- UID 기반 식별자 사용 (DB auto-increment PK는 내부용)

## 인증

- JWT 토큰으로 사용자 식별, `userUid`를 서비스 메서드에 전달
- 권한 확인은 Service 레이어에서 수행 (`ownerUid.equals(userUid)` 패턴)
- OAuth2 소셜 로그인: kakao, naver, apple, nice

## DB 스키마 변경 기록 (Claude 필독)

`spring.jpa.hibernate.ddl-auto`를 안 씀(수동 반영) — 엔티티에 필드를 추가/삭제하거나 새 엔티티를
만들어 테이블이 새로 생기는 등, **실제 DB 스키마 변경이 필요한 작업을 하면 반드시**
`backend/DB_MIGRATIONS.md`에 실행한(할) 쿼리를 기록한다.

- 파일 맨 아래에 `## YYYY-MM-DD — 한 줄 요약` 섹션을 새로 추가하고, 그 아래 변경 이유 한두 줄 +
  `sql` 코드블록으로 실제 ALTER/CREATE 문을 적는다 (파일 안의 템플릿 참고).
- 기존 항목은 수정/삭제하지 않고 계속 아래로 쌓는다 — 이 파일이 실서버 DB에 뭐가 반영됐고 뭐가 아직
  안 됐는지 확인하는 유일한 기록임.
- 로컬 개발 DB에서만 확인하고 끝내지 말 것 — 실서버는 별도로 이 쿼리를 실행해줘야 반영된다는 걸
  사용자에게 알려줄 것.
