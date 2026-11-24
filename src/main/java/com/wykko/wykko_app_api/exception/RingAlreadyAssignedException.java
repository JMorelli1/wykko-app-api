package com.wykko.wykko_app_api.exception;

public class RingAlreadyAssignedException extends EventApiException {
    public RingAlreadyAssignedException(Long id) {
        super(409, "RING_ALREADY_ASSIGNED", String.format("Ring %s is already assigned to another event", id));
    }
}
