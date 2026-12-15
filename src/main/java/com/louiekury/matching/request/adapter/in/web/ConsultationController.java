package com.louiekury.matching.request.adapter.in.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import com.louiekury.matching.request.adapter.in.web.dto.request.ConsultationRequestBody;
import com.louiekury.matching.offer.VeterinarianOfferService;
import com.louiekury.matching.request.adapter.in.web.dto.response.AssignmentReleaseResponse;
import com.louiekury.matching.request.adapter.in.web.dto.response.ConsultationResponse;
import com.louiekury.matching.request.adapter.in.web.dto.response.MatchingCancellationResponse;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import com.louiekury.matching.request.adapter.in.web.dto.response.MatchingStatusResponse;
import java.util.UUID;

import com.louiekury.matching.global.web.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import com.louiekury.matching.request.application.port.in.GetConsultationListUseCase;
import com.louiekury.matching.request.application.port.in.dto.ConsultationListPage;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "상담 신청과 매칭")
@RestController
@RequestMapping("/api/consultations")
@RequiredArgsConstructor
public class ConsultationController {

    private final ConsultationWebAdapter adapter;
    private final ConsultationRequestVerifier verifier;
    private final GetConsultationListUseCase consultationList;
    private final VeterinarianOfferService offers;

    @Operation(summary = "내 매칭 요청 목록 조회 (상담 이력 연동 전)",
        description = "보호자 본인의 매칭 요청 목록을 조회합니다. 상담 이력 전체가 아닙니다. petId와 status로 필터링하며 page는 0부터, size는 1~100입니다. 인증 실패는 401, 입력 오류는 400입니다.")
    @GetMapping
    public ResponseEntity<ApiResponse<ConsultationListPage>> list(
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
        @Parameter(description = "반려동물 ID 필터") @RequestParam(value = "petId", required = false) String petId,
        @Parameter(description = "매칭 상태 필터") @RequestParam(value = "status", required = false) String status,
        @Parameter(description = "페이지 번호. 0부터 시작하며 기본값은 0") @RequestParam(value = "page", required = false) String page,
        @Parameter(description = "페이지 크기. 기본값 20, 최대 100") @RequestParam(value = "size", required = false) String size) {
        return ResponseEntity.ok(ApiResponse.success(consultationList.get(authorization, petId, status, page, size)));
    }

    @Operation(summary = "매칭 요청 취소",
        description = "매칭 대기 중인 본인 요청을 취소합니다. requestId는 상담 ID가 아닌 매칭 요청 ID이며 본문은 비워 둡니다. 이미 취소된 요청은 같은 결과를 반환합니다. 완료 또는 만료 요청은 409입니다.")
    @PostMapping("/{requestId}/cancellation")
    public ResponseEntity<ApiResponse<MatchingCancellationResponse>> cancel(
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
        @Parameter(description = "매칭 요청 ID. 실제 상담 ID와 다릅니다") @PathVariable UUID requestId,
        HttpServletRequest request) throws IOException {
        verifier.authenticate(authorization);

        if (request.getContentLengthLong() > 0 || request.getInputStream().read() != -1) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }

        return adapter.cancel(authorization, requestId);
    }

    @Operation(summary = "상담 종료 후 수의사 배정 해제",
        description = "보호자 또는 배정된 수의사가 상담을 끝낸 뒤 수의사 배정을 해제합니다. requestId는 매칭 요청 ID이며 본문은 비워 둡니다. 이미 해제된 배정도 같은 결과를 반환합니다.")
    @PostMapping("/{requestId}/assignment-release")
    public ResponseEntity<ApiResponse<AssignmentReleaseResponse>> releaseAssignment(
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
        @Parameter(description = "매칭 요청 ID. 실제 상담 ID와 다릅니다") @PathVariable UUID requestId,
        HttpServletRequest request) throws IOException {
        UUID account = verifier.authenticate(authorization);
        if (request.getContentLengthLong() > 0 || request.getInputStream().read() != -1) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }
        return ResponseEntity.ok(ApiResponse.success(offers.release(account, requestId)));
    }

    @Operation(summary = "매칭 상태 조회",
        description = "본인 매칭 요청의 상태와 배정 정보를 조회합니다. requestId는 상담 ID가 아닙니다. 입력 오류는 400, 인증 실패는 401, 없는 요청이나 타인의 요청은 404입니다.")
    @GetMapping("/{requestId}/matching")
    public ResponseEntity<ApiResponse<MatchingStatusResponse>> getMatchingStatus(
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
        @Parameter(description = "매칭 요청 ID. 실제 상담 ID와 다릅니다") @PathVariable UUID requestId) {
        return adapter.getMatchingStatus(authorization, requestId);
    }

    @Operation(summary = "상담 신청",
        description = "반려동물을 지정해 매칭을 신청합니다. 진료 과목을 생략하면 전체 과목에서 찾습니다. Bearer 인증과 Idempotency-Key가 필요하며 동일 키로 다른 내용을 제출하면 409입니다. 입력 오류는 400, 외부 서비스 장애는 503입니다.")
    @PostMapping
    public ResponseEntity<ApiResponse<ConsultationResponse>> apply(
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
        @Parameter(description = "중복 요청을 구분할 멱등 키") @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody ConsultationRequestBody body) {
        return adapter.apply(authorization, idempotencyKey, body);
    }
}
