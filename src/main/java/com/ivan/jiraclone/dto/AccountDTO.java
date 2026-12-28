package com.ivan.jiraclone.dto;

import com.ivan.jiraclone.enums.SubscriptionStatus;
import lombok.Data;

/** What people see about their own account. For anyone else use UserDTO. */
@Data
public class AccountDTO {
    private Long id;
    private String username;
    private String email;
    private String role;
    private String avatarUrl;
    private SubscriptionStatus subscriptionStatus;
    /** The shared demo account. It cannot be changed, so the profile page shows no forms. */
    private boolean demo;
}
