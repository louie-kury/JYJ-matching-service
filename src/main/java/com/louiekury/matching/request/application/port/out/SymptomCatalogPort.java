package com.louiekury.matching.request.application.port.out;

import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import java.util.List;

public interface SymptomCatalogPort {
    int count();

    List<MedicalSubjectResult> list();
}
