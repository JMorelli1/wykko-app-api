package com.wykko.wykko_app_api.annotation;

import com.wykko.wykko_app_api.model.validators.OddValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Constraint(validatedBy = OddValidator.class)
@ReportAsSingleViolation
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface Odd {
    String message() default "Value must be an odd integer";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}