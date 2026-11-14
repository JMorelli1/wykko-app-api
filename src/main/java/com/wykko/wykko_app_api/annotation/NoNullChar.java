package com.wykko.wykko_app_api.annotation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Pattern;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(value = {ElementType.FIELD, ElementType.PARAMETER})
@Retention(value = RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
@ReportAsSingleViolation
@Pattern(regexp = "^[^\\u0000]*$", message = "Null characters (\\u0000) are not allowed")
public @interface NoNullChar {
  String message() default "Null characters are not allowed";
  Class<?>[] groups() default {};
  Class<? extends Payload>[] payload() default {};
}
