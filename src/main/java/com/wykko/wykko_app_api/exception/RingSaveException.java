package com.wykko.wykko_app_api.exception;

public class RingSaveException extends RuntimeException {
    public RingSaveException(String msg) {
        super(msg);
    }
    public RingSaveException(String msg, Error err) {
        super(msg, err);
    }
}
