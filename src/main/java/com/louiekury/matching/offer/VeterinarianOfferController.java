package com.louiekury.matching.offer;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.Operation;
import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "수의사 매칭 제안")
@RestController
@RequestMapping("/api/veterinarians/me/matching-offers")
@RequiredArgsConstructor
public class VeterinarianOfferController {

    private final ConsultationRequestVerifier verifier;
    private final VeterinarianOfferService service;

    @Operation(summary = "수의사 매칭 제안 목록 조회",
        description = "인증된 수의사에게 현재 유효한 매칭 제안 목록을 반환합니다. 인증 실패는 401입니다.")
    @GetMapping
    public ApiResponse<List<OfferResponse>> list(@Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization) {
        return ApiResponse.success(service.list(verifier.authenticate(authorization)));
    }

    @Operation(summary = "수의사 매칭 제안 수락",
        description = "수의사 본인에게 온 제안을 수락하고 매칭을 확정합니다. 제안이 만료되었거나 다른 수의사가 먼저 수락한 경우 충돌할 수 있습니다.")
    @PostMapping("/{offerId}/acceptance")
    public ApiResponse<AcceptanceResponse> accept(@Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
                                                   @Parameter(description = "수의사 매칭 제안 ID") @PathVariable UUID offerId) {
        return ApiResponse.success(service.accept(verifier.authenticate(authorization), offerId));
    }

    @Getter
    @AllArgsConstructor
    public static class OfferResponse {
        @Schema(description = "매칭 제안 ID")
        private final UUID offerId;
        @Schema(description = "매칭 요청 ID")
        private final UUID requestId;
        @Schema(description = "제안에 연결된 병원 ID. 시드 데이터에는 UUID가 아닌 식별자도 있다")
        private final String hospitalId;
        @Schema(description = "요청 위치와 병원 사이 거리(미터)")
        private final int distanceMeters;
        @Schema(description = "상담 방식")
        private final String channel;
        @Schema(description = "요청한 반려동물 이름")
        private final String petName;
        @Schema(description = "요청 증상")
        private final String symptom;
    }

    @Getter
    @AllArgsConstructor
    public static class AcceptanceResponse {
        @Schema(description = "매칭 제안 ID")
        private final UUID offerId;
        @Schema(description = "매칭 요청 ID")
        private final UUID requestId;
        @Schema(description = "수락 후 매칭 요청 상태")
        private final String status;
    }
}
