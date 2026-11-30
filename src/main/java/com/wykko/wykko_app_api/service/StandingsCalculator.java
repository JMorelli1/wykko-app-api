package com.wykko.wykko_app_api.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class StandingsCalculator {
    private static final List<Integer> PLACEMENT_POINTS = List.of(10, 8, 6, 4);

    private StandingsCalculator() {}

    static List<Placement> calculate(Set<Long> entryIds, Collection<List<JudgeScore>> scoresByChair) {
        Map<Long, Long> totals = new HashMap<>();
        entryIds.forEach(entryId -> totals.put(entryId, 0L));

        // For each judge, award placement points to the four highest raw scores.
        for (var chairScores : scoresByChair) {
            var ranked = chairScores.stream()
                    .sorted(Comparator.comparing(JudgeScore::value).reversed())
                    .limit(PLACEMENT_POINTS.size())
                    .toList();
            for (int index = 0; index < ranked.size(); index++) {
                totals.merge(ranked.get(index).entryId(), PLACEMENT_POINTS.get(index).longValue(), Long::sum);
            }
        }

        // All entries have the same number of judges, so totals order the exact averages.
        var rankedEntries = entryIds.stream()
                .sorted(Comparator.<Long>comparingLong(totals::get).reversed().thenComparingLong(Long::longValue))
                .toList();
        List<Placement> placements = new ArrayList<>();
        long previousTotal = -1;
        int place = 0;
        for (int index = 0; index < rankedEntries.size(); index++) {
            Long entryId = rankedEntries.get(index);
            long total = totals.get(entryId);
            // Equal totals share a place. The next distinct total uses its position in the list (1, 2, 2, 4).
            if (total != previousTotal) {
                place = index + 1;
                previousTotal = total;
            }
            placements.add(new Placement(entryId, total, place <= PLACEMENT_POINTS.size() ? place : null));
        }
        return placements;
    }

    record JudgeScore(Long entryId, BigDecimal value) {}

    record Placement(Long entryId, long total, Integer place) {}
}
