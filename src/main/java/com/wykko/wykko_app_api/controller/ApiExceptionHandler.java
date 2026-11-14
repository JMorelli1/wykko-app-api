package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.exception.TournamentSaveException;
import com.wykko.wykko_app_api.exception.TournamentValidationException;
import com.wykko.wykko_app_api.model.dto.ApiError;
import com.wykko.wykko_app_api.model.dto.ValidationApiError;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
 
@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(com.wykko.wykko_app_api.exception.EventApiException.class)
    ResponseEntity<ApiError> eventError(com.wykko.wykko_app_api.exception.EventApiException exception) {
        return ResponseEntity.status(exception.getStatus()).body(new ApiError(exception.getCode(), exception.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ApiError> invalidInput(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_INPUT", "Invalid account fields or password"));
    }
 
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> invalidJson(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_INPUT", "Invalid JSON or account role"));
    }
 
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> duplicateEmail(DataIntegrityViolationException exception) {
        return ResponseEntity.status(409).body(new ApiError("EMAIL_EXISTS", "An account with that email already exists"));
    }
 
    @ExceptionHandler(com.wykko.wykko_app_api.exception.CompetitorValidationException.class)
    ResponseEntity<ValidationApiError> invalidCompetitor(com.wykko.wykko_app_api.exception.CompetitorValidationException ex) {
        return ResponseEntity.badRequest().body(new ValidationApiError(
                "INVALID_INPUT", "One or more competitor fields are invalid", ex.getIssues()));
    }

    @ExceptionHandler(com.wykko.wykko_app_api.exception.CompetitorNotFoundException.class)
    ResponseEntity<ApiError> competitorNotFound(com.wykko.wykko_app_api.exception.CompetitorNotFoundException ex) {
        return ResponseEntity.status(404).body(new ApiError("REGISTRATION_NOT_FOUND", ex.getMessage()));
    }

    @ExceptionHandler(com.wykko.wykko_app_api.exception.CompetitorDeleteBlockedException.class)
    ResponseEntity<ApiError> competitorDeleteBlocked(com.wykko.wykko_app_api.exception.CompetitorDeleteBlockedException ex) {
        return ResponseEntity.status(409).body(new ApiError("DELETE_BLOCKED", ex.getMessage()));
    }

    // Exceptions for tournaments.
 
    @ExceptionHandler(TournamentValidationException.class)
    ResponseEntity<ValidationApiError> invalidTournament(TournamentValidationException exception) {
        return ResponseEntity.badRequest().body(new ValidationApiError(
                "INVALID_INPUT", "One or more tournament fields are invalid", exception.getIssues()));
    }
 
    @ExceptionHandler(TournamentNotFoundException.class)
    ResponseEntity<ApiError> tournamentNotFound(TournamentNotFoundException exception) {
        return ResponseEntity.status(404).body(new ApiError("TOURNAMENT_NOT_FOUND", "Tournament not found"));
    }
 
    @ExceptionHandler(TournamentSaveException.class)
    ResponseEntity<ApiError> tournamentSaveFailed(TournamentSaveException exception) {
        // The cause was already logged by the service; nothing internal is sent to the client.
        return ResponseEntity.status(500).body(new ApiError("TOURNAMENT_SAVE_FAILED", "The tournament could not be saved"));
    }
 
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiError> invalidIdentifier(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_ID", "The identifier in the URL is not valid"));
    }
}
