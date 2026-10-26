package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.model.dto.AccountResponse;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import com.wykko.wykko_app_api.security.SessionLifetime;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.time.Instant;

@RestController
public class AuthController {
    public record CsrfResponse(String token, String headerName) {}

    @GetMapping("/auth/csrf")
    public ResponseEntity<CsrfResponse> csrf(CsrfToken token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new CsrfResponse(token.getToken(), token.getHeaderName()));
    }

    @GetMapping("/auth/me")
    public ResponseEntity<AccountResponse.CurrentAccount> currentAccount(
            @AuthenticationPrincipal AccountPrincipal account, HttpSession session) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(AccountResponse.CurrentAccount.from(
                account, (Instant) session.getAttribute(SessionLifetime.EXPIRES_AT)));
    }
}
