package com.wykko.wykko_app_api.exception;

public class TournamentNotFoundException extends RuntimeException {
    public TournamentNotFoundException(Long id) {
        super("No tournament with id " + id);
    }
}
