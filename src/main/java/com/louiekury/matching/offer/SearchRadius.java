package com.louiekury.matching.offer;

final class SearchRadius {

    static final int[] STEPS_M = {
        500, 1_000, 1_500, 5_000, 10_000, 20_000, 50_000, 100_000, 200_000, 500_000
    };

    private SearchRadius() {
    }

    static int scheduled(long elapsedSeconds) {
        int index = (int) Math.min(Math.max(elapsedSeconds, 0) / 10, 4);
        return STEPS_M[index];
    }

    static int covering(int baselineMeters, double nearestMeters) {
        if (!Double.isFinite(nearestMeters) || nearestMeters <= baselineMeters) {
            return baselineMeters;
        }
        int needed = nearestMeters >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.ceil(nearestMeters);
        for (int step : STEPS_M) {
            if (step >= needed) {
                return Math.max(step, baselineMeters);
            }
        }
        return Math.max(needed, baselineMeters);
    }
}
