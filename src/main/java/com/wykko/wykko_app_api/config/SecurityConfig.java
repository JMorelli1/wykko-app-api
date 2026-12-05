package com.wykko.wykko_app_api.config;

import java.time.Clock;
import java.time.Instant;
import java.util.function.Supplier;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import com.wykko.wykko_app_api.model.dto.ApiError;
import com.wykko.wykko_app_api.model.dto.SessionSettings;
import com.wykko.wykko_app_api.model.dto.AccountResponse.CurrentAccount;
import com.wykko.wykko_app_api.repository.UserRepository;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import com.wykko.wykko_app_api.security.DemoAccounts;
import com.wykko.wykko_app_api.security.SessionAccountFilter;
import com.wykko.wykko_app_api.security.SessionLifetime;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
public class SecurityConfig {
    private static CsrfTokenRequestHandler headerOnlyCsrfHandler() {
        var masked = new XorCsrfTokenRequestAttributeHandler();
        return new CsrfTokenRequestHandler() {
            @Override
            public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> token) {
                masked.handle(request, response, token);
            }
            @Override
            public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken token) {
                return request.getHeader(token.getHeaderName()) == null ? null : masked.resolveCsrfTokenValue(request, token);
            }
        };
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationProvider accountAuthenticationProvider,
                                            UserRepository users, DemoAccounts demos, Clock clock, SessionSettings settings, ObjectMapper json) throws Exception {
        var contexts = new HttpSessionSecurityContextRepository();
        var csrf = new HttpSessionCsrfTokenRepository();
        csrf.setHeaderName("X-CSRF-TOKEN");
        return http
                .authenticationProvider(accountAuthenticationProvider)
                .securityContext(context -> context.securityContextRepository(contexts))
                .addFilterBefore(new SessionAccountFilter(users, demos, clock, contexts), CsrfFilter.class)
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, "/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/login", "/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/auth/me").authenticated()
                        .requestMatchers(HttpMethod.GET, "/users", "/users/*").hasAuthority("users:read")
                        .requestMatchers(HttpMethod.POST, "/users").hasAuthority("users:create")
                        .requestMatchers(HttpMethod.POST, "/users/*/password").hasAuthority("users:manage")
                        .requestMatchers(HttpMethod.PATCH, "/users/*").hasAuthority("users:manage")
                        .requestMatchers(HttpMethod.DELETE, "/users/*").hasAuthority("users:manage")
                        .requestMatchers(HttpMethod.GET, "/tournaments", "/tournaments/*").hasAuthority("tournaments:read")
                        .requestMatchers(HttpMethod.PATCH, "/tournaments/*").hasAuthority("tournaments:manage")
                        .requestMatchers(HttpMethod.GET, "/tournaments/*/results/export").hasAuthority("tournaments:manage")
                        .requestMatchers(HttpMethod.POST, "/tournaments", "/tournaments/*/activate", "/tournaments/*/close").hasAuthority("tournaments:manage")
                        .requestMatchers(HttpMethod.GET, "/tournaments/*/competitors", "/tournaments/*/competitors/*").hasAuthority("competitors:manage")
                        .requestMatchers(HttpMethod.POST, "/tournaments/*/competitors").hasAuthority("competitors:manage")
                        .requestMatchers(HttpMethod.PATCH, "/tournaments/*/competitors/*").hasAuthority("competitors:manage")
                        .requestMatchers(HttpMethod.DELETE, "/tournaments/*/competitors/*").hasAuthority("competitors:manage")
                        .requestMatchers(HttpMethod.GET, "/tournaments/*/events", "/tournaments/*/events/*").hasAnyAuthority("tournaments:manage", "ROLE_SCOREKEEPER")
                        .requestMatchers(HttpMethod.POST, "/tournaments/*/events").hasAuthority("tournaments:manage")
                        .requestMatchers(HttpMethod.GET, "/me/assigned-tournaments").hasRole("SCOREKEEPER")
                        .requestMatchers(HttpMethod.GET, "/tournaments/*/events/*/available-rings", "/tournaments/*/events/*/eligible-competitors").hasAnyAuthority("tournaments:manage", "ROLE_SCOREKEEPER")
                        .requestMatchers(HttpMethod.PATCH, "/tournaments/*/events/assignScorekeeper").hasAuthority("tournaments:manage")
                        .requestMatchers(HttpMethod.PATCH, "/tournaments/*/events/assignToRing").hasAnyAuthority("tournaments:manage", "ROLE_SCOREKEEPER")
                        .requestMatchers(HttpMethod.PATCH, "/tournaments/*/events/*").hasAnyAuthority("tournaments:manage", "ROLE_SCOREKEEPER")
                        .requestMatchers(HttpMethod.DELETE, "/tournaments/*/events/*").hasAuthority("tournaments:manage")
                        .requestMatchers(HttpMethod.GET, "/tournaments/*/events/*/entries").hasAnyAuthority("tournaments:manage", "ROLE_SCOREKEEPER")
                        .requestMatchers(HttpMethod.POST, "/tournaments/*/events/*/entries").hasAnyAuthority("tournaments:manage", "ROLE_SCOREKEEPER")
                        .requestMatchers(HttpMethod.DELETE, "/tournaments/*/events/*/entries/*").hasAnyAuthority("tournaments:manage", "ROLE_SCOREKEEPER")
                        .requestMatchers(HttpMethod.GET, "/tournaments/*/events/*/scores").hasAuthority("scores:write")
                        .requestMatchers(HttpMethod.PUT, "/tournaments/*/events/*/scores").hasAuthority("scores:write")
                        .requestMatchers(HttpMethod.POST, "/tournaments/*/events/*/scores/calculate").hasAuthority("scores:calculate")
                        .requestMatchers(HttpMethod.POST, "/tournaments/*/events/*/scores/post").hasAuthority("scores:post")
                        .requestMatchers(HttpMethod.POST, "/tournaments/*/events/*/scores/unpost").hasAuthority("scores:unpost")
                        .requestMatchers(HttpMethod.GET, "/tournaments/*/events/*/scores/published")
                        .hasAnyAuthority("tournaments:manage", "ROLE_SCOREKEEPER")
                        .requestMatchers(HttpMethod.GET, "/tournaments/*/rings", "/tournaments/*/rings/*").hasAuthority("rings:read")
                        .requestMatchers(HttpMethod.POST, "/tournaments/*/rings").hasAuthority("rings:manage")
                        .requestMatchers(HttpMethod.PATCH, "/tournaments/*/rings/*").hasAuthority("rings:manage")
                        .requestMatchers(HttpMethod.DELETE, "/tournaments/*/rings/*").hasAuthority("rings:manage")
                        .anyRequest().denyAll())
                .httpBasic(basic -> basic.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .csrf(config -> config.csrfTokenRepository(csrf).csrfTokenRequestHandler(headerOnlyCsrfHandler()))
                .formLogin(form -> form.loginPage("/auth/login").loginProcessingUrl("/auth/login")
                        .usernameParameter("email")
                        .authenticationDetailsSource(request -> {
                            String email = request.getParameter("email");

                            // The framework trims usernames; reject whitespace rather than change the address supplied.
                            if (email != null && !email.equals(email.trim())) throw new BadCredentialsException("Invalid credentials");

                            return new WebAuthenticationDetailsSource().buildDetails(request);
                        })
                        .successHandler((request, response, authentication) -> {
                            var session = request.getSession();
                            SessionLifetime.start(session, clock, settings);

                            // The form filter saves the context before this handler. Session writes commit with the response.
                            response.setContentType("application/json");
                            response.setHeader("Cache-Control", "no-store");

                            json.writeValue(response.getOutputStream(), CurrentAccount.from(
                                    (AccountPrincipal) authentication.getPrincipal(),
                                    (Instant) session.getAttribute(SessionLifetime.EXPIRES_AT)));
                        })
                        .failureHandler((request, response, exception) ->
                                ApiError.write(response, json, 401, "INVALID_CREDENTIALS", "Invalid email or password")))
                .logout(logout -> logout
                        .logoutRequestMatcher(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/auth/logout"))
                        .invalidateHttpSession(true).clearAuthentication(true).deleteCookies(settings.cookieName())
                        .logoutSuccessHandler((request, response, authentication) -> {
                            response.setHeader("Cache-Control", "no-store");
                            response.setStatus(204);
                        }))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) ->
                                ApiError.write(response, json, 401, "UNAUTHENTICATED", "A valid session is required"))
                        .accessDeniedHandler((request, response, exception) -> {
                            boolean invalidCsrf = exception instanceof CsrfException;
                            ApiError.write(response, json, 403, invalidCsrf ? "INVALID_CSRF" : "FORBIDDEN",
                                    invalidCsrf ? "Fetch a fresh CSRF token and retry" : "Insufficient permissions");
                        }))
                .requestCache(cache -> cache.disable())
                .build();
    }
}