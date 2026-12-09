package com.louiekury.matching.request.application.port.out;

import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import java.util.List;

public interface GetMedicalSubjectsPort {
    List<MedicalSubjectResult> getMedicalSubjects();
}
