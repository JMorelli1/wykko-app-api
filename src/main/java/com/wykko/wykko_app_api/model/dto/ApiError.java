package com.wykko.wykko_app_api.model.dto;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import tools.jackson.databind.ObjectMapper;

public record ApiError(String code, String message) {
    public static void write(HttpServletResponse response, ObjectMapper json, int status,
                             String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setHeader("Cache-Control", "no-store");
        json.writeValue(response.getOutputStream(), new ApiError(code, message));
    }
}
