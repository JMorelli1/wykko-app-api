package com.wykko.wykko_app_api.model.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record SaveScoreRequest(
        @NotNull @JsonDeserialize(using = EntryIdDeserializer.class) Long entryId,
        @NotNull @JsonDeserialize(using = ChairNumberDeserializer.class) Integer judgeChairNumber,
        @NotNull @DecimalMin("0") @DecimalMax("10") @Digits(integer = 2, fraction = 3)
        @JsonDeserialize(using = ScoreDeserializer.class) BigDecimal score) {

    static final class EntryIdDeserializer extends ValueDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Long.class, "Expected an integer entry ID");
            }
            return parser.getLongValue();
        }
    }

    static final class ChairNumberDeserializer extends ValueDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Integer.class, "Expected an integer judge chair number");
            }
            return parser.getIntValue();
        }
    }
}
