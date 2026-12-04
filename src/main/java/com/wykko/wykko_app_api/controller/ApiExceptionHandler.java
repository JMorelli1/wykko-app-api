package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.exception.*;
import com.wykko.wykko_app_api.model.dto.ApiError;
import com.wykko.wykko_app_api.model.dto.ValidationApiError;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Comparator;

@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler {

    // Handles @Valid json deserializer constraints and field mappings
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ValidationApiError> invalidFields(MethodArgumentNotValidException exception) {
        var fields = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new ValidationApiError.FieldIssue(error.getField(), error.getDefaultMessage()))
                .distinct()
                .sorted(Comparator.comparing(ValidationApiError.FieldIssue::field)
                        .thenComparing(ValidationApiError.FieldIssue::message))
                .toList();
        return ResponseEntity.badRequest().body(new ValidationApiError(
                "INVALID_INPUT", "One or more fields are invalid", fields));
    }

    // Handlers for authentication and user account services

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> invalidJson(HttpMessageNotReadableException exception) {
        log.warn("A request body could not be read.");
        return ResponseEntity.badRequest().body(new ApiError("INVALID_INPUT", "Invalid JSON or account role"));
    }
 
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> duplicateEmail(DataIntegrityViolationException exception) {
        log.warn("Duplicate email: {}", exception.getMessage(), exception);
        return ResponseEntity.status(409).body(new ApiError("EMAIL_EXISTS", "An account with that email already exists"));
    }

    @ExceptionHandler(UserApiException.class)
    ResponseEntity<ValidationApiError> userError(UserApiException exception) {
        return ResponseEntity.status(exception.status()).body(new ValidationApiError(
                exception.code(), exception.getMessage(), exception.fields()));
    }

    // Handlers for competitor services
 
    @ExceptionHandler(com.wykko.wykko_app_api.exception.CompetitorValidationException.class)
    ResponseEntity<ValidationApiError> invalidCompetitor(com.wykko.wykko_app_api.exception.CompetitorValidationException ex) {
        log.warn("Invalid competitor registration: {}", ex.getMessage(), ex);
        return ResponseEntity.badRequest().body(new ValidationApiError(
                "INVALID_INPUT", "One or more competitor fields are invalid", ex.getIssues()));
    }

    @ExceptionHandler(com.wykko.wykko_app_api.exception.CompetitorNotFoundException.class)
    ResponseEntity<ApiError> competitorNotFound(com.wykko.wykko_app_api.exception.CompetitorNotFoundException ex) {
        log.warn("Competitor not found: {}", ex.getMessage(), ex);
        return ResponseEntity.status(404).body(new ApiError("REGISTRATION_NOT_FOUND", ex.getMessage()));
    }

    @ExceptionHandler(com.wykko.wykko_app_api.exception.CompetitorDeleteBlockedException.class)
    ResponseEntity<ApiError> competitorDeleteBlocked(com.wykko.wykko_app_api.exception.CompetitorDeleteBlockedException ex) {
        log.warn("Competitor delete blocked: {}", ex.getMessage(), ex);
        return ResponseEntity.status(409).body(new ApiError("DELETE_BLOCKED", ex.getMessage()));
    }

    // Exceptions for tournaments.
 
    @ExceptionHandler(TournamentValidationException.class)
    ResponseEntity<ValidationApiError> invalidTournament(TournamentValidationException exception) {
        log.warn("Invalid tournament: {}", exception.getMessage(), exception);
        return ResponseEntity.badRequest().body(new ValidationApiError(
                "INVALID_INPUT", "One or more tournament fields are invalid", exception.getIssues()));
    }
 
    @ExceptionHandler(TournamentNotFoundException.class)
    ResponseEntity<ApiError> tournamentNotFound(TournamentNotFoundException exception) {
        log.warn("Tournament not found: {}", exception.getMessage(), exception);
        return ResponseEntity.status(404).body(new ApiError("TOURNAMENT_NOT_FOUND", "Tournament not found"));
    }
 
    @ExceptionHandler(TournamentConflictException.class)
    ResponseEntity<ApiError> tournamentConflict(TournamentConflictException exception) {
        return ResponseEntity.status(409).body(new ApiError(exception.code(), exception.getMessage()));
    }

    @ExceptionHandler(TournamentSaveException.class)
    ResponseEntity<ApiError> tournamentSaveFailed(TournamentSaveException exception) {
        log.error("Tournament save failed: {}", exception.getMessage(), exception);
        // The cause was already logged by the service; nothing internal is sent to the client.
        return ResponseEntity.status(500).body(new ApiError("TOURNAMENT_SAVE_FAILED", "The tournament could not be saved"));
    }
 
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiError> invalidIdentifier(MethodArgumentTypeMismatchException exception) {
        log.warn("Invalid identifier: {}", exception.getMessage(), exception);
        return ResponseEntity.badRequest().body(new ApiError("INVALID_ID", "The identifier in the URL is not valid"));
    }


    // Handlers for the Ring services

    @ExceptionHandler(RingNotFoundException.class)
    ResponseEntity<ApiError> ringNotFound(RingNotFoundException exception){
        log.warn(exception.getMessage(), exception);
        return ResponseEntity.status(404).body(new ApiError("RING_NOT_FOUND", "Ring not found."));
    }

    @ExceptionHandler(RingSaveException.class)
    ResponseEntity<ApiError> ringSaveFailed(RingSaveException exception) {
        log.error("Ring save failed: {}", exception.getMessage(), exception);
        return ResponseEntity.internalServerError().body(new ApiError("RING_SAVE_FAILED", "The ring could not be saved"));
    }

    @ExceptionHandler(RingDeleteException.class)
    ResponseEntity<ApiError> ringDeleteFailed(RingDeleteException exception) {
        log.error("Ring delete failed", exception);
        return ResponseEntity.internalServerError().body(new ApiError("RING_DELETE_FAILED", "The ring could not be deleted"));
    }

    // Handlers for event services

    @ExceptionHandler(EventApiException.class)
    ResponseEntity<ApiError> eventError(EventApiException exception) {
        log.error(exception.getMessage(), exception);
        return ResponseEntity.status(exception.getStatus()).body(new ApiError(exception.getCode(), exception.getMessage()));
    }

    // Catch all handler for unexcepted errors

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpectedError(Exception exception) {
        log.error("Unexpected error: {}", exception.getMessage(), exception);
        return ResponseEntity.status(500).body(new ApiError("UNEXPECTED_ERROR", "An unexpected error occurred"));
    }
}
