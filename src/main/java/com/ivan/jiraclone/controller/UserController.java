package com.ivan.jiraclone.controller;

import com.ivan.jiraclone.dto.AccountDTO;
import com.ivan.jiraclone.dto.ChangePasswordRequest;
import com.ivan.jiraclone.dto.UserDTO;
import com.ivan.jiraclone.service.UserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.security.Principal;
import java.util.List;

/**
 * Everything that changes an account is under /me and takes the person from the login token.
 * There is no address with an id that changes somebody.
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public List<UserDTO> getAllUsers() {
        return userService.getAllUsers();
    }

    @GetMapping("/developers")
    public List<UserDTO> getDevelopers() {
        return userService.getDevelopers();
    }

    @GetMapping("/{id}")
    public UserDTO getUserById(@PathVariable Long id) {
        return userService.convertToDTO(userService.getUserById(id));
    }

    @GetMapping("/{id}/avatar")
    public String getAvatar(@PathVariable Long id) {
        return userService.getAvatar(id);
    }

    @GetMapping("/me")
    public AccountDTO getMyAccount(Principal principal) {
        return userService.getAccount(principal);
    }

    @DeleteMapping("/me")
    public void deleteMyAccount(Principal principal) {
        userService.deleteAccount(principal);
    }

    @PostMapping("/me/upload")
    public String uploadAvatar(@RequestPart MultipartFile avatar, Principal principal) {
        return userService.uploadAvatar(principal, avatar);
    }

    /** Returns a new login token, because the token holds the username. */
    @PutMapping("/me/username")
    public String updateUsername(@RequestBody String username, Principal principal) {
        return userService.updateUsername(principal, username);
    }

    @PutMapping("/me/change-password")
    public String changePassword(@Valid @RequestBody ChangePasswordRequest request, Principal principal) {
        return userService.changePassword(principal, request);
    }
}
