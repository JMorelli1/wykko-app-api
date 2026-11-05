package com.wykko.wykko_app_api.exception;

import com.wykko.wykko_app_api.model.dto.ValidationApiError.FieldIssue;
 
import java.util.List;
 
public class TournamentValidationException extends RuntimeException {
    private final List<FieldIssue> issues;
 
    public TournamentValidationException(List<FieldIssue> issues) {
        super("Invalid tournament fields");
        this.issues = List.copyOf(issues);
    }
 
    public List<FieldIssue> getIssues() {
        return issues;
    }
}
