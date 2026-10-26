package com.wykko.wykko_app_api.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import com.wykko.wykko_app_api.TestcontainersConfiguration;
import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.model.enums.AccountRole;

import jakarta.persistence.EntityManager;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class UserRepositoryTests {
    private User admin;
    private User alexUser;
    private User samUser;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void beforeEach(){
        List<User> users = userRepository.saveAll(List.of(
            User.builder().firstName("Demo").lastName("Admin").accountRole(AccountRole.ADMIN).email("admin@wykko.example").build(),
            User.builder().firstName("Alex").lastName("Smith").accountRole(AccountRole.SCOREKEEPER).email("alex@example.com").build(),
            User.builder().firstName("Sam").lastName("Jones").accountRole(AccountRole.SCOREKEEPER).email("sam@example.com").build()
        ));
        admin = users.get(0);
        alexUser = users.get(1);
        samUser = users.get(2);
    }

    @AfterEach
    void afterEach(){
        entityManager.flush();
        entityManager.clear(); 
    }

    @Test
    void accountRoleSurvivesDatabaseRoundTrip() {
        assertThat(userRepository.findByEmail(admin.getEmail())).hasValueSatisfying(user ->
                assertThat(user.getAccountRole()).isEqualTo(AccountRole.ADMIN));
        assertThat(userRepository.findByEmail("alex@example.com")).hasValueSatisfying(user ->
                assertThat(user.getAccountRole()).isEqualTo(AccountRole.SCOREKEEPER));
    }

    @Test
    void findAllReturnsSavedUsers() {
        assertThat(userRepository.findAll())
            .extracting(User::getId)
            .containsAll(Arrays.asList(alexUser.getId(), samUser.getId()));
    }

    @Test
    void findByEmailReturnsSavedUser() {
        assertThat(userRepository.findByEmail("alex@example.com")).hasValueSatisfying(user -> {
            assertThat(user.getId()).isEqualTo(alexUser.getId()).isNotNull();
            assertThat(user.getFirstName()).isEqualTo("Alex");
            assertThat(user.getLastName()).isEqualTo("Smith");
            assertThat(user.getEmail()).isEqualTo("alex@example.com");
            assertThat(user.getCreatedAt()).isNotNull();
        });
    }

    @Test
    void findByEmailReturnsEmptyWhenEmailDoesNotExist() {
        assertThat(userRepository.findByEmail("missing@example.com").isEmpty()).isTrue();
    }
}
