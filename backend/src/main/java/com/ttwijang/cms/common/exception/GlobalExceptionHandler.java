package com.ttwijang.cms.common.exception;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import lombok.extern.slf4j.Slf4j;

/**
 * 공통 예외 응답 (2026-12-04).
 *
 * 예전엔 핸들러가 없어서 서비스의 "사용자 입력 오류"(IllegalArgumentException, 197곳)가 전부 500으로 나갔고,
 * 검증 실패(@Valid)는 "Validation failed for object=..." 영어 메시지, DB 제약 위반은 SQL 문구가 그대로 화면에 노출됐다.
 *
 * 응답 본문은 Spring 기본 오류 형식(timestamp·status·error·message·path)을 그대로 유지한다 — 앱·관리자 화면은
 * {@code error.response.data.message}만 읽으므로 메시지는 예전과 같고 상태 코드만 바로잡힌다.
 *
 * 여기서 처리하지 않는 예외(@ResponseStatus 예외, ResponseStatusException, AccessDeniedException 등)는 기존대로
 * Spring/Spring Security가 처리한다 — 모든 Exception을 잡는 핸들러는 두지 않는다(@PreAuthorize의 403/401을 가로채므로).
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 서비스의 비즈니스 규칙 위반 — 사용자에게 보여줄 메시지 */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> illegalArgument(IllegalArgumentException e, HttpServletRequest req) {
        return body(HttpStatus.BAD_REQUEST, e.getMessage(), req);
    }

    /** "지금 상태에서는 처리할 수 없음"(이미 가입 완료, 지급 계좌 등록 불가 등) — 메시지는 사용자용 한국어 */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> illegalState(IllegalStateException e, HttpServletRequest req) {
        log.warn("처리 불가 상태 {} {} — {}", req.getMethod(), req.getRequestURI(), e.getMessage());
        return body(HttpStatus.CONFLICT, e.getMessage(), req);
    }

    @ExceptionHandler({ MethodArgumentNotValidException.class, BindException.class })
    public ResponseEntity<Map<String, Object>> validation(BindException e, HttpServletRequest req) {
        FieldError fe = e.getBindingResult().getFieldError();
        String msg = fe != null && fe.getDefaultMessage() != null
                ? fe.getDefaultMessage()
                : "입력값을 확인해주세요.";
        return body(HttpStatus.BAD_REQUEST, msg, req);
    }

    @ExceptionHandler({ HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class })
    public ResponseEntity<Map<String, Object>> badFormat(Exception e, HttpServletRequest req) {
        log.warn("잘못된 요청 형식 {} {} — {}", req.getMethod(), req.getRequestURI(), e.getMessage());
        return body(HttpStatus.BAD_REQUEST, "요청 형식이 올바르지 않습니다.", req);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> tooLarge(MaxUploadSizeExceededException e, HttpServletRequest req) {
        return body(HttpStatus.PAYLOAD_TOO_LARGE, "파일 용량이 너무 큽니다.", req);
    }

    /** UNIQUE 등 DB 제약 위반 — 대개 중복 요청(연타). SQL 문구는 로그에만 남긴다 */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> conflict(DataIntegrityViolationException e, HttpServletRequest req) {
        log.warn("DB 제약 위반 {} {} — {}", req.getMethod(), req.getRequestURI(), e.getMostSpecificCause().getMessage());
        return body(HttpStatus.CONFLICT, "이미 처리되었거나 중복된 요청입니다. 새로고침 후 확인해주세요.", req);
    }

    /** 행 잠금 대기 초과·데드락 — 동시에 같은 대상을 처리한 경우 */
    @ExceptionHandler({ PessimisticLockingFailureException.class, ObjectOptimisticLockingFailureException.class })
    public ResponseEntity<Map<String, Object>> lockFailure(Exception e, HttpServletRequest req) {
        log.warn("잠금 충돌 {} {} — {}", req.getMethod(), req.getRequestURI(), e.getMessage());
        return body(HttpStatus.CONFLICT, "다른 요청과 동시에 처리되었습니다. 잠시 후 다시 시도해주세요.", req);
    }

    private ResponseEntity<Map<String, Object>> body(HttpStatus status, String message, HttpServletRequest req) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("timestamp", LocalDateTime.now().toString());
        b.put("status", status.value());
        b.put("error", status.getReasonPhrase());
        b.put("message", message);
        b.put("path", req.getRequestURI());
        return ResponseEntity.status(status).body(b);
    }
}
