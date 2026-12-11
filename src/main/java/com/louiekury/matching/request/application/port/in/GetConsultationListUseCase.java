package com.louiekury.matching.request.application.port.in;

import com.louiekury.matching.request.application.port.in.dto.ConsultationListPage;

public interface GetConsultationListUseCase {
    ConsultationListPage get(String authorization, String petId, String status, String page, String size);
}
