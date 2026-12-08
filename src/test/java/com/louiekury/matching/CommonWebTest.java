package com.louiekury.matching;

import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import jakarta.validation.Valid;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,org.springframework.boot.liquibase.autoconfigure.LiquibaseAutoConfiguration")
@AutoConfigureMockMvc
@Import(CommonWebTest.Config.class)
class CommonWebTest {
    @MockitoBean JdbcTemplate jdbcTemplate;
    @Autowired
    MockMvc mvc;
    @TestConfiguration
    static class Config {
        @Bean
        TestController testController() {
            return new TestController();
        }
    }
    @Getter
    @Setter
    @NoArgsConstructor
    static class Input {
        @NotBlank
        private String name;
    }
    @RestController
    static class TestController {
        @GetMapping("/test/success")
        ApiResponse<String> success() {
            return ApiResponse.success("ok");
        }
        @PostMapping("/test/input")
        ApiResponse<String> input(@Valid @RequestBody Input input) {
            return ApiResponse.success(input.getName());
        }
        @GetMapping("/test/conflict")
        ApiResponse<String> conflict() {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        @GetMapping("/test/conflict-null")
        ApiResponse<String> conflictNull() {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, (String) null);
        }
        @GetMapping("/test/failure")
        ApiResponse<String> failure() {
            throw new IllegalStateException("private secret");
        }
    }
    @Test
    void successContainsOnlyData() throws Exception {
        mvc.perform(get("/test/success"))
            .andExpect(status().isOk())
            .andExpect(content().json("{\"data\":\"ok\"}", true));
    }
    @Test
    void validInputReturnsName() throws Exception {
        mvc.perform(post("/test/input").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"loui\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data").value("loui"));
    }
    @Test
    void invalidInputReturns400() throws Exception {
        mvc.perform(post("/test/input").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.message").exists())
            .andExpect(jsonPath("$.data").doesNotExist());
    }
    @Test
    void methodNotAllowedPreservesAllowHeader() throws Exception {
        mvc.perform(post("/test/success"))
            .andExpect(status().isMethodNotAllowed())
            .andExpect(header().string("Allow", org.hamcrest.Matchers.containsString("GET")))
            .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }
    @Test
    void businessStateConflictReturns409() throws Exception {
        mvc.perform(get("/test/conflict"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("STATE_CONFLICT"))
            .andExpect(jsonPath("$.message").isNotEmpty())
            .andExpect(jsonPath("$.data").doesNotExist());
    }
    @Test
    void businessConflictWithNullMessageReturnsDefaultMessage() throws Exception {
        mvc.perform(get("/test/conflict-null"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("STATE_CONFLICT"))
            .andExpect(jsonPath("$.message").value("현재 상태에서는 요청을 처리할 수 없습니다."));
    }
    @Test
    void unexpectedFailureDoesNotExposeDetails() throws Exception {
        mvc.perform(get("/test/failure"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("private secret"))));
    }
    @Test
    void missingPathReturns404() throws Exception {
        mvc.perform(get("/no-such-path"))
            .andExpect(status().isNotFound());
    }
}
