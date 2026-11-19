package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.model.entity.Ring;

public record RingResponse(
    Long ringId,
    String name,
    String location,
    Long tournamentId
){
    public static RingResponse from(Ring ring) {
        return new RingResponse(
            ring.getId(),
            ring.getName(),
            ring.getLocation(),
            ring.getTournament().getId()
        );
    }
}
