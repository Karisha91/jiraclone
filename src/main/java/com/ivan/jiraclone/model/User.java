package com.ivan.jiraclone.model;


import com.ivan.jiraclone.enums.SubscriptionStatus;
import jakarta.persistence.*;
import lombok.Data;

@Data
@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false)
    private String role;

    private String avatarUrl;

    private SubscriptionStatus subscriptionStatus;

    /** Shared by all visitors of the demo, so nobody may change the account itself. */
    @Column(nullable = false)
    private boolean demo;

}
