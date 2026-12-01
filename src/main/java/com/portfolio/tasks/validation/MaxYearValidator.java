package com.portfolio.tasks.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.time.LocalDate;

public class MaxYearValidator implements ConstraintValidator<MaxYear, LocalDate> {

    private int maxYear;

    @Override
    public void initialize(MaxYear annotation) {
        this.maxYear = annotation.value();
    }

    @Override
    public boolean isValid(LocalDate value, ConstraintValidatorContext context) {
        return value == null || value.getYear() <= maxYear;
    }
}
