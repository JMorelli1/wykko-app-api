package com.wykko.wykko_app_api.security;

import com.wykko.wykko_app_api.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.time.Clock;

/** Runs after context loading and before CSRF, logout and authorization. */
public class SessionAccountFilter extends OncePerRequestFilter {
    private final UserRepository users;
    private final DemoAccounts demos;
    private final Clock clock;
    private final SecurityContextRepository contexts;

    public SessionAccountFilter(UserRepository users, DemoAccounts demos, Clock clock,
                                SecurityContextRepository contexts) {
        this.users = users;
        this.demos = demos;
        this.clock = clock;
        this.contexts = contexts;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()) {
            var session = request.getSession(false);
            AccountPrincipal refreshed = null;
            if (authentication.getPrincipal() instanceof AccountPrincipal principal && SessionLifetime.valid(session, clock)) {
                refreshed = users.findById(principal.id())
                        .filter(demos::eligible)
                        .filter(user -> user.getCredentialVersion() == principal.credentialVersion())
                        .map(AccountPrincipal::from).orElse(null);
            }
            if (refreshed == null) {
                if (session != null) session.invalidate();
                SecurityContextHolder.clearContext();
            } else {
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        refreshed, null, refreshed.getAuthorities()));
                SecurityContextHolder.setContext(context);
                contexts.saveContext(context, request, response);
            }
        }
        chain.doFilter(request, response);
    }
}
