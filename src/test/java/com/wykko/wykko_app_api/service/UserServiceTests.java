package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.model.User;
import com.wykko.wykko_app_api.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTests {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserService userService;

    @Test
    void getUsersReturnsAllUsersFromRepository() {
        User alex = new User("Alex", "Smith", "alex@example.com");
        User sam = new User("Sam", "Jones", "sam@example.com");
        when(userRepository.findAll()).thenReturn(List.of(alex, sam));

        assertThat(userService.getUsers()).containsExactly(alex, sam);
    }

    @Test
    void getUsersReturnsEmptyListWhenThereAreNoUsers() {
        when(userRepository.findAll()).thenReturn(List.of());

        assertThat(userService.getUsers()).isEmpty();
    }
}
