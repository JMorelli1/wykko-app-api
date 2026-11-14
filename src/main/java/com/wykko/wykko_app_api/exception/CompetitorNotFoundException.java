package com.wykko.wykko_app_api.exception;

public class CompetitorNotFoundException extends RuntimeException {
    public CompetitorNotFoundException() { super("Competitor registration not found"); }
}
