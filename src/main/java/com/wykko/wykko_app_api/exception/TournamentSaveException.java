package com.wykko.wykko_app_api.exception;

// The tournament was valid but the database could not save it.
public class TournamentSaveException extends RuntimeException {
    public TournamentSaveException(Throwable cause) {
        super("The tournament could not be saved", cause);
    }
}
