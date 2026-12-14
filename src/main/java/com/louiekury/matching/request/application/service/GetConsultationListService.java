package com.louiekury.matching.request.application.service;

import com.louiekury.matching.request.application.port.in.GetConsultationListUseCase;
import com.louiekury.matching.request.application.port.in.dto.ConsultationListPage;
import com.louiekury.matching.request.application.port.out.ConsultationListStore;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GetConsultationListService implements GetConsultationListUseCase {

    private static final Set<String> STATUSES = Set.of("MATCHING", "MATCHED", "CANCELLED", "EXPIRED");
    private final ConsultationRequestVerifier verifier;
    private final ConsultationListStore store;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ConsultationListPage get(String authorization, String petId, String status, String page, String size) {

        UUID caregiverId = verifier.authenticate(authorization);

        UUID pet;
        int pageNumber;
        int pageSize;
        try {
            pet = petId == null ? null : UUID.fromString(petId);

            if (petId != null && !pet.toString().equalsIgnoreCase(petId)) throw new IllegalArgumentException();

            pageNumber = page == null ? 0 : Integer.parseInt(page);
            pageSize = size == null ? 20 : Integer.parseInt(size);

            if (pageNumber < 0 || pageSize < 1 || pageSize > 100 || (status != null && !STATUSES.contains(status))) {
                throw new IllegalArgumentException();
            }

        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }
        return store.find(caregiverId, pet, status, pageNumber, pageSize);
    }
}
