package com.louiekury.matching.request.application.port.out;

import com.louiekury.matching.request.application.port.in.dto.ConsultationListPage;
import java.util.UUID;

public interface ConsultationListStore {
    ConsultationListPage find(UUID caregiverId, UUID petId, String status, int page, int size);
}
