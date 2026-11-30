package com.wykko.wykko_app_api.exception;

public class TournamentConflictException extends RuntimeException {
    private final String code;

    public TournamentConflictException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
