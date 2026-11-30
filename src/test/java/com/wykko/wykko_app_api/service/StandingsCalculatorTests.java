package com.wykko.wykko_app_api.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.wykko.wykko_app_api.service.StandingsCalculator.JudgeScore;
import com.wykko.wykko_app_api.service.StandingsCalculator.Placement;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class StandingsCalculatorTests {
    @Test
    void includesAllCompetitorsTiedForFourth() {
        assertThat(calculate(new int[][] {{9, 8, 7, 6, 5, 4}, {9, 8, 7, 5, 6, 4}, {9, 8, 7, 4, 5, 6}}))
                .containsExactly(new Placement(1L, 30, 1), new Placement(2L, 24, 2), new Placement(3L, 18, 3),
                        new Placement(4L, 4, 4), new Placement(5L, 4, 4), new Placement(6L, 4, 4));
    }

    @Test
    void leavesAGapAfterTiedSecondPlace() {
        assertThat(calculate(new int[][] {{9, 8, 7, 6}, {9, 8, 7, 6}, {9, 6, 8, 7}}))
                .containsExactly(new Placement(1L, 30, 1), new Placement(2L, 20, 2),
                        new Placement(3L, 20, 2), new Placement(4L, 14, 4));
    }

    @Test
    void ranksARecordedZeroAndAwardsNoPointsBelowFourth() {
        assertThat(calculate(new int[][] {{0, 10}}))
                .containsExactly(new Placement(2L, 10, 1), new Placement(1L, 8, 2));
        assertThat(calculate(new int[][] {{10, 9, 8, 7, 6}}))
                .containsExactly(new Placement(1L, 10, 1), new Placement(2L, 8, 2), new Placement(3L, 6, 3),
                        new Placement(4L, 4, 4), new Placement(5L, 0, null));
    }

    private static List<Placement> calculate(int[][] rawScoresByChair) {
        var entryIds = IntStream.rangeClosed(1, rawScoresByChair[0].length).mapToObj(id -> (long) id).toList();
        var scoresByChair = Arrays.stream(rawScoresByChair)
                .map(chair -> IntStream.range(0, chair.length)
                        .mapToObj(index -> new JudgeScore(entryIds.get(index), BigDecimal.valueOf(chair[index])))
                        .toList())
                .toList();
        return StandingsCalculator.calculate(Set.copyOf(entryIds), scoresByChair);
    }
}
