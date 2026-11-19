package com.wykko.wykko_app_api.exception;

public class UserAccountCreationException extends IllegalArgumentException {
    public UserAccountCreationException(String msg) {
        super(msg);
    }
}

