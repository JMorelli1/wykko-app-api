package com.wykko.wykko_app_api.exception;

public class EventApiException extends RuntimeException {
    private final int status;
    private final String code;
    public EventApiException(int status, String code, String message) {
        this(status, code, message, null);
    }
    public EventApiException(int status, String code, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.code = code;
    }
    public EventApiException(Throwable cause) {
        this(500, "EVENT_SAVE_FAILED", "The event could not be saved", cause);
    }
    public int getStatus() { return status; }
    public String getCode() { return code; }
}
