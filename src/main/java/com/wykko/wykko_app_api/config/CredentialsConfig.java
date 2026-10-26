package com.wykko.wykko_app_api.config;

import com.wykko.wykko_app_api.repository.UserRepository;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import com.wykko.wykko_app_api.security.DemoAccounts;
import com.wykko.wykko_app_api.service.UserService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
public class CredentialsConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        // Delegating format; new hashes use bcrypt with its default work factor of 10.
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    UserDetailsService accountDetailsService(UserRepository repository, DemoAccounts demoAccounts) {
        return email -> repository.findByEmail(email)
                .filter(demoAccounts::eligible)
                .filter(user -> user.getPasswordHash() != null && !user.getPasswordHash().isBlank())
                .map(user -> new LoginAccount(AccountPrincipal.from(user), user.getPasswordHash()))
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
    }

    @Bean
    AuthenticationProvider accountAuthenticationProvider(UserDetailsService accounts, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(accounts) {
            @Override
            protected void additionalAuthenticationChecks(UserDetails user, UsernamePasswordAuthenticationToken authentication) {
                if (authentication.getCredentials() == null || !UserService.validPassword(authentication.getCredentials().toString())) {
                    throw new BadCredentialsException("Invalid credentials");
                }
                try {
                    super.additionalAuthenticationChecks(user, authentication);
                } catch (IllegalArgumentException exception) {
                    // A corrupt or unsupported stored hash must fail like any other bad credentials.
                    throw new BadCredentialsException("Invalid credentials");
                }
            }

            @Override
            protected Authentication createSuccessAuthentication(Object principal, Authentication authentication,
                                                                  UserDetails user) {
                return super.createSuccessAuthentication(((LoginAccount) user).account, authentication, user);
            }
        };
        provider.setPasswordEncoder(encoder);
        return provider;
    }

    /** Short-lived credential holder used only by the authentication provider. */
    private static final class LoginAccount extends org.springframework.security.core.userdetails.User {
        private final AccountPrincipal account;

        private LoginAccount(AccountPrincipal account, String hash) {
            super(account.email(), hash, account.getAuthorities());
            this.account = account;
        }

        @Override
        public String toString() { return "LoginAccount[id=" + account.id() + "]"; }
    }
}
