package com.wykko.wykko_app_api.model.validators;

import com.wykko.wykko_app_api.annotation.Odd;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.stereotype.Component;

@Component
public class OddValidator implements ConstraintValidator<Odd, Integer> {

    @Override
    public boolean isValid(Integer value, ConstraintValidatorContext context) {
        return value == null || value % 2 != 0;
    }
}
