package com.wykko.wykko_app_api.exception;

public class RingNotFoundException extends RuntimeException {
    public RingNotFoundException(Long id) {
        super("No ring with id " + id);
    }
}
