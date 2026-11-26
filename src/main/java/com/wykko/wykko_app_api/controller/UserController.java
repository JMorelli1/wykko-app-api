package com.wykko.wykko_app_api.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.wykko.wykko_app_api.exception.UserApiException;
import com.wykko.wykko_app_api.model.dto.AccountResponse;
import com.wykko.wykko_app_api.model.dto.CreateAccountRequest;
import com.wykko.wykko_app_api.model.dto.PatchUserRequest;
import com.wykko.wykko_app_api.model.dto.ReplacePasswordRequest;
import com.wykko.wykko_app_api.service.UserService;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/users")
public class UserController {
    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping
    public List<AccountResponse> list(@RequestParam(required = false) String role) {
        if (role != null && !"scorekeeper".equals(role)) {
            throw UserApiException.invalid("role", "Use 'scorekeeper' to filter the user list.");
        }
        var accounts = role == null ? users.getUsers() : users.getScorekeepers();
        return accounts.stream().map(AccountResponse::from).toList();
    }

    @PostMapping
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody CreateAccountRequest request) {
        return ResponseEntity.status(201).body(AccountResponse.from(users.createAccount(request)));
    }

    @GetMapping("/{id}")
    public AccountResponse get(@PathVariable Long id) {
        return AccountResponse.from(users.getUser(id));
    }

    @PatchMapping("/{id}")
    public AccountResponse edit(@PathVariable Long id, @RequestBody PatchUserRequest request) {
        return AccountResponse.from(users.editUser(id, request));
    }

    @PostMapping("/{id}/password")
    public ResponseEntity<Void> replacePassword(@PathVariable Long id,
                                                 @Valid @RequestBody ReplacePasswordRequest request) {
        users.replacePassword(id, request.password());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        users.deleteUser(id);
        return ResponseEntity.noContent().build();
    }
}
