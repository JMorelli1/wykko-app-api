package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.model.entity.Score;
import java.math.BigDecimal;

public record ScoreResponse(Long eventId, Long eventEntryId, Long registrationId, int judgeChairNumber, BigDecimal score) {
    public static ScoreResponse from(Score score) {
        return new ScoreResponse(score.getEvent().getId(), score.getEntry().getId(),
                score.getEntry().getRegistration().getId(), score.getJudgeChairNumber(), score.getValue());
    }
}
