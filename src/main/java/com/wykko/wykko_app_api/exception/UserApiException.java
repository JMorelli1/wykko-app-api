package com.wykko.wykko_app_api.exception;

import java.util.List;

import com.wykko.wykko_app_api.model.dto.ValidationApiError.FieldIssue;

public class UserApiException extends RuntimeException {
    private final int status;
    private final String code;
    private final List<FieldIssue> fields;

    public UserApiException(int status, String code, String message, List<FieldIssue> fields) {
        super(message);
        this.status = status;
        this.code = code;
        this.fields = List.copyOf(fields);
    }

    public static UserApiException invalid(String field, String message) {
        return new UserApiException(400, "INVALID_INPUT", "One or more fields are invalid",
                List.of(new FieldIssue(field, message)));
    }

    public int status() { return status; }
    public String code() { return code; }
    public List<FieldIssue> fields() { return fields; }
}
