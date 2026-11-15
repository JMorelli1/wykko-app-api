package com.wykko.wykko_app_api.exception;

public class RingDeleteException extends RuntimeException {
    public RingDeleteException(Throwable cause) {
        super("The ring could not be deleted", cause);
    }
}
