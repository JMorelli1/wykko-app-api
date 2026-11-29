package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.model.entity.EventResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

public record CalculationResponse(Long eventId, int judgeCount, List<Standing> standings) {
    /** Builds a response from the nonempty result rows for one calculation. */
    public static CalculationResponse from(List<EventResult> results) {
        EventResult first = results.getFirst();
        List<Standing> standings = results.stream()
                .sorted(Comparator.comparing(EventResult::getPlace, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(result -> result.getEntry().getId()))
                .map(Standing::from)
                .toList();
        return new CalculationResponse(first.getEventId(), first.getJudgeCount(), standings);
    }

    public record Standing(Long eventEntryId, Long registrationId, String firstName, String lastName,
            long placementTotal, BigDecimal average, Integer place) {
        private static Standing from(EventResult result) {
            var entry = result.getEntry();
            BigDecimal average = BigDecimal.valueOf(result.getPlacementTotal())
                    .divide(BigDecimal.valueOf(result.getJudgeCount()), 6, RoundingMode.HALF_UP);
            return new Standing(entry.getId(), entry.getRegistration().getId(), result.getFirstName(),
                    result.getLastName(), result.getPlacementTotal(), average, result.getPlace());
        }
    }
}
