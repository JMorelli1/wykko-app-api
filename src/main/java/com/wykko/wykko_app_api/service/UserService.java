package com.wykko.wykko_app_api.service;

import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.wykko.wykko_app_api.exception.UserApiException;
import com.wykko.wykko_app_api.model.dto.ValidationApiError.FieldIssue;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import org.hibernate.exception.ConstraintViolationException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.wykko.wykko_app_api.model.dto.CreateAccountRequest;
import com.wykko.wykko_app_api.model.dto.PatchUserRequest;
import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.repository.UserRepository;
import com.wykko.wykko_app_api.security.DemoAccounts;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;
    private final PasswordEncoder encoder;
    private final Validator validator;

    public List<User> getUsers() { return userRepository.findAll(); }

    @Transactional
    public User createAccount(CreateAccountRequest request) {
        if (request == null) {
            throw UserApiException.invalid("body", "Enter account details.");
        }
        validateFields(request, false);
        boolean scorekeeper = request.accountRole() == AccountRole.SCOREKEEPER;
        validateName(request.firstName(), "firstName");
        validateName(request.lastName(), "lastName");
        validateEmail(request.email(), null);

        var user = User.builder()
                .firstName(scorekeeper ? request.firstName().trim() : request.firstName())
                .lastName(scorekeeper ? request.lastName().trim() : request.lastName())
                .email(request.email())
                .accountRole(request.accountRole())
                .passwordHash(encodePassword(request.initialPassword(), "initialPassword"))
                .build();
        return saveAccount(user);
    }

    public List<User> getScorekeepers() {
        return userRepository.findAllByAccountRoleAndDemoAccountFalse(AccountRole.SCOREKEEPER)
                .stream().filter(UserService::isManagedScorekeeper).toList();
    }

    public User getUser(Long id) {
        return managedScorekeeper(userRepository.findById(id));
    }

    @Transactional
    public User editUser(Long id, PatchUserRequest changes) {
        var user = managedScorekeeper(userRepository.findForUpdate(id));
        validateFields(changes, true);
        validateName(changes.firstName(), "firstName");
        validateName(changes.lastName(), "lastName");
        validateEmail(changes.email(), id);
        if (changes.firstName() != null) user.setFirstName(changes.firstName().trim());
        if (changes.lastName() != null) user.setLastName(changes.lastName().trim());
        if (changes.email() != null) user.setEmail(changes.email());
        return saveAccount(user);
    }

    @Transactional
    public void replacePassword(Long id, String password) {
        var user = managedScorekeeper(userRepository.findForUpdate(id));
        user.setPasswordHash(encodePassword(password, "password"));
        user.setCredentialVersion(user.getCredentialVersion() + 1);
    }

    @Transactional
    public void deleteUser(Long id) {
        userRepository.delete(managedScorekeeper(userRepository.findForUpdate(id)));
    }

    private void validateFields(Object input, boolean partial) {
        var issues = validator.validate(input).stream()
                .filter(issue -> !partial || issue.getInvalidValue() != null)
                .map(issue -> new FieldIssue(issue.getPropertyPath().toString(), issue.getMessage()))
                .sorted(Comparator.comparing(FieldIssue::field).thenComparing(FieldIssue::message))
                .toList();
        if (!issues.isEmpty()) {
            throw new UserApiException(400, "INVALID_INPUT", "One or more fields are invalid", issues);
        }
    }

    private static void validateName(String value, String field) {
        if (value != null && value.indexOf('\0') >= 0) {
            throw UserApiException.invalid(field, "Enter a valid name.");
        }
    }

    private void validateEmail(String email, Long id) {
        if (email == null) return;
        if (email.indexOf('\0') >= 0 || !email.equals(email.trim()) || DemoAccounts.EMAILS.contains(email)) {
            throw UserApiException.invalid("email", "Enter a valid email for this account.");
        }
        if (userRepository.findByEmail(email).filter(existing -> !Objects.equals(existing.getId(), id)).isPresent()) {
            throw duplicateEmail();
        }
    }

    private String encodePassword(String password, String field) {
        if (!validPassword(password)) {
            throw UserApiException.invalid(field, "Enter a password of at most 72 UTF-8 bytes.");
        }
        return encoder.encode(password);
    }

    private User saveAccount(User user) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "users_email_key".equals(violation.getConstraintName())) {
                    throw duplicateEmail();
                }
            }
            throw new UserApiException(500, "USER_SAVE_FAILED",
                    "The user account could not be saved.", List.of());
        }
    }

    private static UserApiException duplicateEmail() {
        var message = "An account with that email already exists.";
        return new UserApiException(409, "EMAIL_EXISTS", message, List.of(new FieldIssue("email", message)));
    }

    private static boolean isManagedScorekeeper(User user) {
        return user.getAccountRole() == AccountRole.SCOREKEEPER
                && !user.isDemoAccount() && !DemoAccounts.EMAILS.contains(user.getEmail());
    }

    private static User managedScorekeeper(Optional<User> user) {
        return user.filter(UserService::isManagedScorekeeper).orElseThrow(() ->
                new UserApiException(404, "USER_NOT_FOUND", "User account not found.", List.of()));
    }

    public static boolean validPassword(String password) {
        return password != null && !password.isBlank() && password.indexOf('\0') < 0
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
