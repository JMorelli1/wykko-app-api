package com.wykko.wykko_app_api.exception;

import java.util.List;
import com.wykko.wykko_app_api.model.dto.ValidationApiError.FieldIssue;

public class CompetitorValidationException extends RuntimeException {
    private final List<FieldIssue> issues;
    public CompetitorValidationException(List<FieldIssue> issues) {
        super("Invalid competitor registration");
        this.issues = List.copyOf(issues);
    }
    public List<FieldIssue> getIssues() { return issues; }
}
