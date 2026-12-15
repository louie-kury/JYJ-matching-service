package com.louiekury.matching.offer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class OfferHospitalIdTest {
    @Test void seedHospitalIdIsReturnedWithoutUuidParsing() {
        String hospitalId = "h1000000-0000-4000-8000-000000000001";
        var offer = new VeterinarianOfferController.OfferResponse(
            UUID.fromString("22222222-2222-4222-8222-222222222222"),
            UUID.fromString("33333333-3333-4333-8333-333333333333"),
            hospitalId, 0, "CHAT", "반려동물", "증상");
        assertEquals(hospitalId, offer.getHospitalId());
    }
}
