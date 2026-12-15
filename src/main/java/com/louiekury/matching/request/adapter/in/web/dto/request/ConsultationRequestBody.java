package com.louiekury.matching.request.adapter.in.web.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class ConsultationRequestBody {

    @NotNull
    private UUID petId;

    private UUID medicalSubjectId;

    @Pattern(regexp = "DISTANCE|RATING")
    private String preference;

    @NotNull
    private Boolean isEmergency;

    @NotBlank @Pattern(regexp = "CHAT|VIDEO")
    private String channel;

    @Size(max = 200)
    private String symptom;

    @NotNull @Valid
    private Location location;

    @Size(max = 0)
    private List<UUID> mediaIds;

    @Getter
    @NoArgsConstructor
    public static class Location {
        @NotNull @Digits(integer = 3, fraction = 6) @DecimalMin("-90") @DecimalMax("90")
        private BigDecimal latitude;
        @NotNull @Digits(integer = 3, fraction = 6) @DecimalMin("-180") @DecimalMax("180")
        private BigDecimal longitude;
    }
}
