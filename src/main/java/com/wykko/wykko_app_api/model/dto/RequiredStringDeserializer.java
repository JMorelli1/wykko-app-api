package com.wykko.wykko_app_api.model.dto;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

// Omitted patch fields have no value. Supplied fields must be JSON strings.
final class RequiredStringDeserializer extends ValueDeserializer<String> {
    @Override
    public String deserialize(JsonParser parser, DeserializationContext context) {
        if (!parser.hasToken(JsonToken.VALUE_STRING)) {
            return context.reportInputMismatch(String.class, "Expected a text value");
        }
        return parser.getString();
    }

    @Override
    public String getNullValue(DeserializationContext context) {
        return context.reportInputMismatch(String.class, "Expected a text value");
    }

    @Override
    public String getAbsentValue(DeserializationContext context) {
        return null;
    }
}
