package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.TestcontainersConfiguration;
import com.wykko.wykko_app_api.model.User;
import com.wykko.wykko_app_api.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class UserRepositoryTests {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void findAllReturnsSavedUsers() {
        User alex = userRepository.save(new User("Alex", "Smith", "alex@example.com"));
        User sam = userRepository.save(new User("Sam", "Jones", "sam@example.com"));
        entityManager.flush();
        entityManager.clear();

        assertThat(userRepository.findAll())
            .extracting(User::getId)
            .containsAll(Arrays.asList(alex.getId(), sam.getId()));
    }

    @Test
    void findByEmailReturnsSavedUser() {
        User saved = userRepository.save(new User("Alex", "Smith", "alex@example.com"));
        entityManager.flush();
        entityManager.clear();

        assertThat(userRepository.findByEmail("alex@example.com")).hasValueSatisfying(user -> {
            assertThat(user.getId()).isEqualTo(saved.getId()).isNotNull();
            assertThat(user.getFirstName()).isEqualTo("Alex");
            assertThat(user.getLastName()).isEqualTo("Smith");
            assertThat(user.getEmail()).isEqualTo("alex@example.com");
            assertThat(user.getCreatedAt()).isNotNull();
        });
    }

    @Test
    void findByEmailReturnsEmptyWhenEmailDoesNotExist() {
        userRepository.save(new User("Alex", "Smith", "alex@example.com"));

        assertThat(userRepository.findByEmail("missing@example.com").isEmpty()).isTrue();
    }
}
