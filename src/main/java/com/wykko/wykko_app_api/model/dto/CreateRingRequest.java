package com.wykko.wykko_app_api.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
 
public record CreateRingRequest(
    @NotBlank(message = "name is required")
    @Size(max = 255, message = "name must be at most 255 characters")
    String name,
    @Size(max = 255, message = "location must be at most 255 characters")
    String location
) {}
