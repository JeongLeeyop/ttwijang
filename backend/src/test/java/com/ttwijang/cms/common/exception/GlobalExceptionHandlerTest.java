package com.ttwijang.cms.common.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.Data;

/** 공통 예외 응답 — 상태 코드와 message가 화면에서 읽는 형식(data.message)으로 나가는지 */
class GlobalExceptionHandlerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new DummyController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void 비즈니스_오류는_400과_원래_메시지() throws Exception {
        mvc.perform(get("/iae"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("이미 신청한 매치입니다."))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/iae"));
    }

    @Test
    void 검증_실패는_필드_메시지() throws Exception {
        mvc.perform(post("/valid").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("이름은 필수입니다"));
    }

    @Test
    void 깨진_JSON은_400() throws Exception {
        mvc.perform(post("/valid").contentType(MediaType.APPLICATION_JSON).content("{broken"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("요청 형식이 올바르지 않습니다."));
    }

    @Test
    void 파라미터_타입_오류는_400() throws Exception {
        mvc.perform(get("/num").param("n", "abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void DB_제약_위반은_409이고_SQL을_숨긴다() throws Exception {
        mvc.perform(get("/dup"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 처리되었거나 중복된 요청입니다. 새로고침 후 확인해주세요."));
    }

    @Test
    void 상태_오류는_409와_원래_메시지() throws Exception {
        mvc.perform(get("/ise"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 회원가입이 완료된 계정입니다."));
    }

    @Data
    static class Req {
        @NotBlank(message = "이름은 필수입니다")
        private String name;
    }

    @RestController
    static class DummyController {
        @GetMapping("/iae")
        public String iae() {
            throw new IllegalArgumentException("이미 신청한 매치입니다.");
        }

        @PostMapping("/valid")
        public String valid(@Valid @RequestBody Req req) {
            return "ok";
        }

        @GetMapping("/num")
        public String num(@RequestParam int n) {
            return "ok";
        }

        @GetMapping("/ise")
        public String ise() {
            throw new IllegalStateException("이미 회원가입이 완료된 계정입니다.");
        }

        @GetMapping("/dup")
        public String dup() {
            throw new DataIntegrityViolationException("Duplicate entry 'x' for key 'uk_secret_column'");
        }
    }
}
