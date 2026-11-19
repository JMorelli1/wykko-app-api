package com.wykko.wykko_app_api.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.wykko.wykko_app_api.model.dto.AccountResponse;
import com.wykko.wykko_app_api.model.dto.CreateAccountRequest;
import com.wykko.wykko_app_api.service.UserService;

import jakarta.validation.Valid;

@RestController
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) { this.userService = userService; }

    @GetMapping("/users")
    public ResponseEntity<List<AccountResponse>> getUsers() {
        return ResponseEntity.ok(userService.getUsers().stream().map(AccountResponse::from).toList());
    }

    @PostMapping("/users")
    public ResponseEntity<AccountResponse> createUser(@Valid @RequestBody CreateAccountRequest request) {
        return ResponseEntity.status(201).body(AccountResponse.from(userService.createAccount(request)));
    }
}
