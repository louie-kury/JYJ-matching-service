package com.louiekury.matching.offer;

import java.util.Comparator;
import java.util.List;

final class OfferCohort {

    private OfferCohort() {
    }

    record Candidate(String vet, String hospital, double distance, double rating) {
    }

    static List<Candidate> choose(List<Candidate> candidates, boolean byRating, int wave) {
        if (candidates.isEmpty()) {
            return List.of();
        }
        if (byRating) {
            List<Double> bands = candidates.stream()
                .map(Candidate::rating)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();
            if (wave < 0 || wave >= bands.size()) {
                return List.of();
            }
            double band = bands.get(wave);
            return candidates.stream()
                .filter(candidate -> Double.compare(candidate.rating(), band) == 0)
                .sorted(Comparator.comparingDouble(Candidate::distance).thenComparing(Candidate::vet))
                .toList();
        }
        List<Integer> bands = new java.util.ArrayList<>();
        int previous = -1;
        for (int step : SearchRadius.STEPS_M) {
            int floor = previous;
            boolean occupied = candidates.stream().anyMatch(candidate -> candidate.distance() > floor && candidate.distance() <= step);
            if (occupied) {
                bands.add(step);
            }
            previous = step;
        }
        if (candidates.stream().anyMatch(candidate -> candidate.distance() > SearchRadius.STEPS_M[SearchRadius.STEPS_M.length - 1])) {
            bands.add(Integer.MAX_VALUE);
        }
        if (wave < 0 || wave >= bands.size()) {
            return List.of();
        }
        double floor = wave == 0 ? -1 : bands.get(wave - 1);
        double ceiling = bands.get(wave);
        return candidates.stream()
            .filter(candidate -> candidate.distance() > floor && candidate.distance() <= ceiling)
            .sorted(Comparator.comparingDouble(Candidate::distance).thenComparing(Candidate::vet))
            .toList();
    }
}
