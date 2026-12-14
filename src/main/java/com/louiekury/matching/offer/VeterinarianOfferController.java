package com.louiekury.matching.offer;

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

@RestController
@RequestMapping("/api/veterinarians/me/matching-offers")
@RequiredArgsConstructor
public class VeterinarianOfferController {

    private final ConsultationRequestVerifier verifier;
    private final VeterinarianOfferService service;

    @GetMapping
    public ApiResponse<List<OfferResponse>> list(@RequestHeader(value = "Authorization", required = false) String authorization) {
        return ApiResponse.success(service.list(verifier.authenticate(authorization)));
    }

    @PostMapping("/{offerId}/acceptance")
    public ApiResponse<AcceptanceResponse> accept(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                   @PathVariable UUID offerId) {
        return ApiResponse.success(service.accept(verifier.authenticate(authorization), offerId));
    }

    @Getter
    @AllArgsConstructor
    public static class OfferResponse {
        private final UUID offerId;
        private final UUID requestId;
        private final UUID hospitalId;
        private final int distanceMeters;
        private final String channel;
    }

    @Getter
    @AllArgsConstructor
    public static class AcceptanceResponse {
        private final UUID offerId;
        private final UUID requestId;
        private final String status;
    }
}
