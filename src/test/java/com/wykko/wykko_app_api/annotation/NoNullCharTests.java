package com.wykko.wykko_app_api.annotation;

import com.wykko.wykko_app_api.model.dto.CreateCompetitorRequest;
import com.wykko.wykko_app_api.model.dto.CreateRingRequest;
import com.wykko.wykko_app_api.model.dto.CreateTournamentRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class NoNullCharTests {
    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    private record Input(@NoNullChar(message = "Custom null character error") String value) {}

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"Ring A", "\t", "First line\nSecond line", "Montréal 東京", "\\u0000"})
    void acceptsNullAndStringsWithoutAnActualNullCharacter(String value) {
        assertThat(validator.validate(new Input(value))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"\0", "\0start", "mid\0dle", "end\0", "first\n\0last", "\0\0"})
    void rejectsNullCharactersAtAnyPositionAndHonorsTheCustomMessage(String value) {
        assertThat(validator.validate(new Input(value))).singleElement().satisfies(violation -> {
            assertThat(violation.getPropertyPath().toString()).isEqualTo("value");
            assertThat(violation.getMessage()).isEqualTo("Custom null character error");
            assertThat(violation.getConstraintDescriptor().getAnnotation()).isInstanceOf(NoNullChar.class);
        });
    }

    static Stream<Arguments> invalidRequestFields() {
        return Stream.of(
                Arguments.of(new CreateRingRequest("Ring\0", "Hall"), "name"),
                Arguments.of(new CreateRingRequest("Ring", "Hall\0"), "location"),
                Arguments.of(new CreateTournamentRequest("Open\0", "Hall", "2026-12-01T10:00:00Z"), "name"),
                Arguments.of(new CreateTournamentRequest("Open", "Hall\0", "2026-12-01T10:00:00Z"), "venue"),
                Arguments.of(new CreateCompetitorRequest("Taylor\0", "Chen"), "firstName"),
                Arguments.of(new CreateCompetitorRequest("Taylor", "Chen\0"), "lastName"));
    }

    @ParameterizedTest
    @MethodSource("invalidRequestFields")
    void rejectsNullCharactersOnEveryAnnotatedRequestField(Object request, String field) {
        assertThat(validator.validate(request)).singleElement().satisfies(violation -> {
            assertThat(violation.getPropertyPath().toString()).isEqualTo(field);
            assertThat(violation.getMessage()).isEqualTo("Null characters are not allowed");
        });
    }
}
