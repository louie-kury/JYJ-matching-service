package com.louiekury.matching.request.application.service;

import com.louiekury.matching.request.application.port.in.GetSymptomsUseCase;
import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import com.louiekury.matching.request.application.port.out.SymptomCatalogPort;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GetSymptomsService implements GetSymptomsUseCase {

    private final SymptomCatalogPort port;

    @Override
    public List<MedicalSubjectResult> getSymptoms() {
        return port.list();
    }
}
