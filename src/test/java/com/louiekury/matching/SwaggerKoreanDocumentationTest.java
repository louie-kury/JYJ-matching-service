package com.louiekury.matching;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
    "SWAGGER_ENABLED=true",
    "SWAGGER_API_DOCS_PATH=/api/docs"
})
@AutoConfigureMockMvc
class SwaggerKoreanDocumentationTest {
    private static final Pattern HANGUL = Pattern.compile("[가-힣]");
    private static final Set<String> HTTP_METHODS = Set.of("get", "post", "put", "patch", "delete");
    private static final Set<String> EXPECTED_OPERATIONS = Set.of(
        "POST /api/veterinarians/me/matching-offers/{offerId}/acceptance",
        "GET /api/veterinarians/me/matching-offers",
        "GET /api/medical-subjects", "GET /api/symptoms",
        "GET /api/consultations", "POST /api/consultations",
        "GET /api/consultations/{requestId}",
        "GET /api/consultations/{requestId}/matching",
        "GET /api/consultations/{requestId}/stream",
        "GET /api/consultations/{requestId}/veterinarian",
        "POST /api/consultations/{requestId}/cancellation",
        "POST /api/consultations/{requestId}/assignment-release",
        "POST /api/consultations/{requestId}/connections",
        "GET /api/consultations/{requestId}/messages",
        "POST /api/consultations/{requestId}/messages",
        "POST /api/consultations/{consultationId}/termination",
        "GET /api/consultations/{consultationId}/termination-actions/{actionId}"
    );

    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbcTemplate;

    private JsonNode docs() throws Exception {
        var result = mvc.perform(get("/api/docs")).andExpect(status().isOk()).andReturn();
        return JsonMapper.builder().build().readTree(result.getResponse().getContentAsString());
    }

    @Test
    void everyExistingOperationHasKoreanSummaryAndDescription() throws Exception {
        JsonNode paths = docs().path("paths");
        Set<String> operations = new HashSet<>();
        for (Map.Entry<String, JsonNode> path : paths.properties()) {
            for (Map.Entry<String, JsonNode> method : path.getValue().properties()) {
                if (!HTTP_METHODS.contains(method.getKey())) continue;
                String label = method.getKey().toUpperCase() + " " + path.getKey();
                operations.add(label);
                assertTrue(HANGUL.matcher(method.getValue().path("summary").asText("")).find(), label + " summary");
                assertTrue(HANGUL.matcher(method.getValue().path("description").asText("")).find(), label + " description");
            }
        }
        assertEquals(EXPECTED_OPERATIONS, operations, "기존 API 경로와 메서드를 유지해야 합니다");
    }

    @Test
    void exposedRequestAndResponseFieldsHaveKoreanDescriptions() throws Exception {
        JsonNode schemas = docs().path("components").path("schemas");
        for (Map.Entry<String, JsonNode> schema : schemas.properties()) {
            // SseEmitter는 프레임워크 내부 타입이며 실제 스트림 이벤트의 응답 DTO가 아닙니다.
            if (schema.getKey().equals("SseEmitter")) continue;
            for (Map.Entry<String, JsonNode> property : schema.getValue().path("properties").properties()) {
                assertTrue(HANGUL.matcher(property.getValue().path("description").asText("")).find(),
                    schema.getKey() + "." + property.getKey() + " description");
            }
        }
    }

    @Test
    void consultationRequestRequiredFieldsRemainUnchanged() throws Exception {
        JsonNode schemas = docs().path("components").path("schemas");
        Set<String> required = new HashSet<>();
        schemas.path("ConsultationRequestBody").path("required").forEach(node -> required.add(node.asText()));
        assertEquals(Set.of("petId", "isEmergency", "channel", "location"), required);
        assertTrue(schemas.path("ConsultationRequestBody").path("properties").has("medicalSubjectId"));
        assertTrue(schemas.path("ConsultationRequestBody").path("properties").has("preference"));
        Set<String> locationRequired = new HashSet<>();
        schemas.path("Location").path("required").forEach(node -> locationRequired.add(node.asText()));
        assertEquals(Set.of("latitude", "longitude"), locationRequired);
    }

    @Test
    void everyOperationHasKoreanGroupName() throws Exception {
        for (Map.Entry<String, JsonNode> path : docs().path("paths").properties()) {
            for (Map.Entry<String, JsonNode> method : path.getValue().properties()) {
                if (!HTTP_METHODS.contains(method.getKey())) continue;
                String group = method.getValue().path("tags").path(0).asText("");
                assertTrue(HANGUL.matcher(group).find(), method.getKey() + " " + path.getKey() + " group");
            }
        }
    }

}
