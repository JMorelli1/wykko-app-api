package com.wykko.wykko_app_api.config;

import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.repository.UserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.Map;


@Configuration
@Profile("demo")
public class DemoAccountsConfig {
    private static final Map<String, AccountRole> ACCOUNTS = Map.of(
            "admin@wykko.example", AccountRole.ADMIN,
            "scorekeeper@wykko.example", AccountRole.SCOREKEEPER);
    
    @Autowired 
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder encoder;

    private static final Logger logger = LoggerFactory.getLogger(DemoAccountsConfig.class);

    /*
        An application runner bean executes as spring is starting the application
    */
    // When the application profile is set to demo provision admin and scorekeeper demo accounts
    @Bean
    ApplicationRunner provisionDemoAccounts() {
        logger.info("Demo profile enabled. Provisioning demo admin and scorekeeper accounts.");
        return args -> ACCOUNTS.forEach((email, role) -> {
            User user = userRepository.findByEmail(email).orElseGet(() -> {
                User created = User.builder().firstName("Demo").accountRole(role).email(email).build();
                created.setAccountRole(role);
                return created;
            });
            if (!user.isDemoAccount() || user.getPasswordHash() == null) {
                user.setDemoAccount(true);
                if (user.getPasswordHash() == null) user.setPasswordHash(encoder.encode("demo"));
                userRepository.save(user);
            }
        });
    }
}
