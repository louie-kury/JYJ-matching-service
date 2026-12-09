package com.louiekury.matching.request.application.port.out;

import java.util.UUID;

public interface MedicalSubjectExistsPort {
    boolean exists(UUID medicalSubjectId);
}
