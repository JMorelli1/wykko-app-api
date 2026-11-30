package com.wykko.wykko_app_api.exception;

public class EventApiException extends RuntimeException {
    private final int status;
    private final String code;
    public EventApiException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
    public EventApiException(Throwable cause) {
        super("The event could not be saved", cause);
        this.status = 500;
        this.code = "EVENT_SAVE_FAILED";
    }
    public int getStatus() { return status; }
    public String getCode() { return code; }
}
