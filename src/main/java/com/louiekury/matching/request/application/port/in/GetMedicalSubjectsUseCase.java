package com.louiekury.matching.request.application.port.in;

import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import java.util.List;

public interface GetMedicalSubjectsUseCase {
    List<MedicalSubjectResult> getMedicalSubjects();
}
