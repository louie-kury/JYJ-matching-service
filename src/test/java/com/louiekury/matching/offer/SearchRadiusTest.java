package com.louiekury.matching.offer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class SearchRadiusTest {

    @ParameterizedTest
    @CsvSource({"0,500", "9,500", "10,1000", "19,1000", "20,1500", "29,1500", "30,5000", "39,5000", "40,10000", "59,10000"})
    void scheduledRadiusFollowsTime(long elapsedSeconds, int expectedMeters) {
        assertEquals(expectedMeters, SearchRadius.scheduled(elapsedSeconds));
    }

    @Test
    void keepsBaselineWhenSomeoneIsAlreadyInside() {
        assertEquals(500, SearchRadius.covering(500, 100));
        assertEquals(500, SearchRadius.covering(500, 500));
        assertEquals(5_000, SearchRadius.covering(5_000, 800));
        assertEquals(500, SearchRadius.covering(500, Double.NaN));
    }

    @ParameterizedTest
    @CsvSource({
        "500,800,1000",
        "500,1200,1500",
        "500,2000,5000",
        "500,8000,10000",
        "500,15000,20000",
        "500,80000,100000",
        "10000,10000.1,20000",
        "500,600000,600000"
    })
    void widensUntilTheNearestPersonFits(int baselineMeters, double nearestMeters, int expectedMeters) {
        assertEquals(expectedMeters, SearchRadius.covering(baselineMeters, nearestMeters));
    }
}
