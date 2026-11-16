package com.wykko.wykko_app_api.exception;

import org.springframework.dao.DataIntegrityViolationException;

public class RingSaveException extends DataIntegrityViolationException {
    public RingSaveException(String msg) {
        super(msg);
    }
    public RingSaveException(String msg, Throwable err) {
        super(msg, err);
    }
}
