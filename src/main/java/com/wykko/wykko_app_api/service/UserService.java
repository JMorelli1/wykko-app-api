package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.model.User;
import com.wykko.wykko_app_api.repository.UserRepository;
import org.springframework.stereotype.Service;

@Service
public class UserService {
    
    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Iterable<User> getUsers() {
        return userRepository.findAll();
    }
}
