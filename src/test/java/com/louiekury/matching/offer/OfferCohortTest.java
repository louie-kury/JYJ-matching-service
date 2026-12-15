package com.louiekury.matching.offer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class OfferCohortTest {

    @Test
    void distanceWaveKeepsOnlyTheCurrentRadius() {
        var near = candidate("near", 180);
        var mid = candidate("mid", 420);
        var far = candidate("far", 1800);
        assertEquals(List.of("near", "mid"), names(OfferCohort.choose(List.of(far, near, mid), false, 0)));
        assertEquals(List.of("far"), names(OfferCohort.choose(List.of(far, near, mid), false, 1)));
        assertEquals(List.of("far"), names(OfferCohort.choose(List.of(far), false, 0)));
    }

    @Test
    void ratingWaveAdvancesOneBandAtATime() {
        var best = List.of(rated("a", 4.8, 900), rated("b", 4.8, 200), rated("c", 3.2, 100));
        assertEquals(List.of("b", "a"), names(OfferCohort.choose(best, true, 0)));
        assertEquals(List.of("c"), names(OfferCohort.choose(best, true, 1)));
        assertEquals(List.of(), names(OfferCohort.choose(best, true, 2)));
    }

    private static OfferCohort.Candidate candidate(String vet, double distance) {
        return new OfferCohort.Candidate(vet, "hospital", distance, 0);
    }

    private static OfferCohort.Candidate rated(String vet, double rating, double distance) {
        return new OfferCohort.Candidate(vet, "hospital", distance, rating);
    }

    private static List<String> names(List<OfferCohort.Candidate> chosen) {
        return chosen.stream().map(OfferCohort.Candidate::vet).toList();
    }
}
