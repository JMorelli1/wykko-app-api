package com.wykko.wykko_app_api.service;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.wykko.wykko_app_api.exception.UserAccountCreationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.wykko.wykko_app_api.model.dto.CreateAccountRequest;
import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.repository.UserRepository;
import com.wykko.wykko_app_api.security.DemoAccounts;

import jakarta.validation.Validator;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final PasswordEncoder encoder;
    private final Validator validator;

    public UserService(UserRepository userRepository, PasswordEncoder encoder, Validator validator) {
        this.userRepository = userRepository;
        this.encoder = encoder;
        this.validator = validator;
    }

    public List<User> getUsers() { return userRepository.findAll(); }

    @Transactional
    public User createAccount(CreateAccountRequest request) {
        if (request == null 
                || !validator.validate(request).isEmpty()
                || !validateNoNullCharacters(List.of(request.firstName(), request.lastName(), request.email()))
                || !validPassword(request.initialPassword()) 
                || DemoAccounts.EMAILS.contains(request.email())) {
            throw new UserAccountCreationException("Invalid account fields or password");
        }

        if (userRepository.findByEmail(request.email()).isPresent()) {
            throw new DataIntegrityViolationException("Email already exists");
        }

        User user = User.builder()
        .firstName(request.firstName())
        .lastName(request.lastName())
        .email(request.email())
        .accountRole(request.accountRole())
        .passwordHash(encoder.encode(request.initialPassword()))
        .build();

        return userRepository.save(user);
    }

    public static boolean validateNoNullCharacters(List<String> fieldList){
        return fieldList.stream().noneMatch(value -> value.indexOf('\0') >= 0);
    }

    public static boolean validPassword(String password) {
        return password != null && !password.isBlank() && password.indexOf('\0') < 0
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
