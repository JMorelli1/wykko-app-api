package com.wykko.wykko_app_api.model.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.wykko.wykko_app_api.model.enums.AccountRole;

import lombok.ToString;
import lombok.EqualsAndHashCode;
import jakarta.persistence.Entity;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import java.util.Date;

@Entity
@Table(name = "users")
@Data
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String firstName;
    private String lastName;
    private String email;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AccountRole accountRole = AccountRole.SCOREKEEPER;
    @JsonIgnore
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @Column(length = 255)
    private String passwordHash;
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean demoAccount;
    @Column(nullable = false)
    private long credentialVersion;
    @CreationTimestamp
    private Date createdAt;

    @Builder 
    public User(String firstName, String lastName, String email, AccountRole accountRole, String passwordHash) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.accountRole = accountRole;
        this.passwordHash = passwordHash;
    }
}
