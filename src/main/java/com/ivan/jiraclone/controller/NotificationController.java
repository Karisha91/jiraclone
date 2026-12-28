package com.ivan.jiraclone.controller;


import com.ivan.jiraclone.dto.NotificationDTO;
import com.ivan.jiraclone.service.NotificationService;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {


    private final NotificationService notificationService;





    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;

    }
    @GetMapping
    public List<NotificationDTO> getNotifications(Principal principal) {
       return notificationService.getNotificationsForCurrentUser(principal);

    }
    @PutMapping("/{id}/read")
    public NotificationDTO markAsRead(@PathVariable Long id, Principal principal) {
        return notificationService.markAsRead(id, principal);
    }



}
