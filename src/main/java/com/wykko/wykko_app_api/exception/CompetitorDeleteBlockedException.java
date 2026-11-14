package com.wykko.wykko_app_api.exception;

public class CompetitorDeleteBlockedException extends RuntimeException {
    public CompetitorDeleteBlockedException() { super("Registration cannot be deleted because scored or posted results exist"); }
}
