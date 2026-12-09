package com.louiekury.matching.request.application.service;

import com.louiekury.matching.request.application.port.in.GetMedicalSubjectsUseCase;
import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import com.louiekury.matching.request.application.port.out.GetMedicalSubjectsPort;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GetMedicalSubjectsService implements GetMedicalSubjectsUseCase {

    private final GetMedicalSubjectsPort port;

    @Override
    public List<MedicalSubjectResult> getMedicalSubjects() {
        return port.getMedicalSubjects();
    }
}
