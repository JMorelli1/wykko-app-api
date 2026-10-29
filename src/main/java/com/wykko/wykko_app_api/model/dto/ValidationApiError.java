package com.wykko.wykko_app_api.model.dto;

import java.util.List;
 
// Same code/message shape as ApiError, plus the individual field problems so a form can show them
public record ValidationApiError(String code, String message, List<FieldIssue> fields) {
    public record FieldIssue(String field, String message) {
    }
}
