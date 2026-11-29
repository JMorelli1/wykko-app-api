package com.wykko.wykko_app_api.service;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

final class PersistenceConstraints {
    private PersistenceConstraints() {}

    static boolean matches(DataIntegrityViolationException exception, String name) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && name.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }
}
