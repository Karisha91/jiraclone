package com.ivan.jiraclone.service;

import com.ivan.jiraclone.Repository.UserRepository;
import com.ivan.jiraclone.Repository.WorkspaceRepository;
import com.ivan.jiraclone.dto.AccountDTO;
import com.ivan.jiraclone.dto.ChangePasswordRequest;
import com.ivan.jiraclone.dto.UserDTO;
import com.ivan.jiraclone.enums.SubscriptionStatus;
import com.ivan.jiraclone.exception.BadRequestException;
import com.ivan.jiraclone.exception.DuplicateResourceException;
import com.ivan.jiraclone.exception.ResourceNotFoundException;
import com.ivan.jiraclone.exception.UnauthorizedException;
import com.ivan.jiraclone.model.User;
import com.ivan.jiraclone.security.JwtUtil;
import jakarta.transaction.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.security.Principal;
import java.util.List;
import java.util.Optional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final CloudinaryService cloudinaryService;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final WorkspaceRepository workspaceRepository;
    private final DeletionService deletionService;

    public UserService(UserRepository userRepository, CloudinaryService cloudinaryService, JwtUtil jwtUtil,
                       PasswordEncoder passwordEncoder, WorkspaceRepository workspaceRepository, DeletionService deletionService) {
        this.userRepository = userRepository;
        this.cloudinaryService = cloudinaryService;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
        this.workspaceRepository = workspaceRepository;
        this.deletionService = deletionService;
    }

    public List<UserDTO> getAllUsers() {
        return convertToDTO(userRepository.findAll());
    }

    public User getUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }

    public User createUser(User user) {
        requireFreeUsername(user.getUsername());
        if (userRepository.findByEmail(user.getEmail()).isPresent()) {
            throw new DuplicateResourceException("An account with this email already exists");
        }
        return saveUnique(user);
    }

    public User findByUsername(String username) {
        return userRepository.findByUsername(username).orElseThrow(() ->  new ResourceNotFoundException("User not found: " + username));
    }

    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    public List<UserDTO> getDevelopers() {
        return convertToDTO(userRepository.findByRole("DEVELOPER"));
    }

    public List<UserDTO> convertToDTO(List<User> users) {
        return users.stream().map(this::convertToDTO).toList();
    }

    public UserDTO convertToDTO(User user) {
        UserDTO dto = new UserDTO();
        dto.setId(user.getId());
        dto.setUsername(user.getUsername());
        dto.setAvatarUrl(user.getAvatarUrl());
        return dto;
    }

    public String getAvatar(Long id) {
        return getUserById(id).getAvatarUrl();
    }

    public void saveUser(User user) {
        userRepository.save(user);
    }

    // --- The account of the person who is logged in ---

    public AccountDTO getAccount(Principal principal) {
        User user = findByUsername(principal.getName());
        AccountDTO dto = new AccountDTO();
        dto.setId(user.getId());
        dto.setUsername(user.getUsername());
        dto.setEmail(user.getEmail());
        dto.setRole(user.getRole());
        dto.setAvatarUrl(user.getAvatarUrl());
        dto.setSubscriptionStatus(user.getSubscriptionStatus() != null ? user.getSubscriptionStatus() : SubscriptionStatus.FREE);
        dto.setDemo(user.isDemo());
        return dto;
    }

    @Transactional
    public void deleteAccount(Principal principal) {
        User user = findChangeable(principal);
        if (workspaceRepository.existsByOwnerId(user.getId())) {
            throw new DuplicateResourceException("Delete your workspaces first. Other people may be using them.");
        }
        deletionService.deleteUser(user.getId());
    }

    public String uploadAvatar(Principal principal, MultipartFile avatar) {
        User user = findChangeable(principal);
        String url = cloudinaryService.upload(avatar);
        user.setAvatarUrl(url);
        userRepository.save(user);
        return url;
    }

    public String updateUsername(Principal principal, String username) {
        User user = findChangeable(principal);
        String newUsername = username.trim();
        if (newUsername.isEmpty()) {
            throw new BadRequestException("The username cannot be empty");
        }
        if (!newUsername.equals(user.getUsername())) {
            requireFreeUsername(newUsername);
            user.setUsername(newUsername);
            saveUnique(user);
        }
        return tokenFor(user);
    }

    public String changePassword(Principal principal, ChangePasswordRequest request) {
        User user = findChangeable(principal);
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            // Not 401: that would tell the frontend that the login itself has ended
            throw new BadRequestException("Old password is incorrect");
        }
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        return tokenFor(user);
    }

    /** Visitors share the demo account. One of them must not be able to lock out or mislead the others. */
    public void requireNotDemo(User user) {
        if (user.isDemo()) {
            throw new UnauthorizedException("The demo account is shared, so it cannot be changed. Create your own account to try this.");
        }
    }

    private User findChangeable(Principal principal) {
        User user = findByUsername(principal.getName());
        requireNotDemo(user);
        return user;
    }

    // --- Subscription, called for events from Stripe ---

    public void upgradeToPremium(Long userId) {
        setSubscription(userId, SubscriptionStatus.PREMIUM);
    }

    public void endPremium(Long userId) {
        setSubscription(userId, SubscriptionStatus.EXPIRED);
    }

    private void setSubscription(Long userId, SubscriptionStatus status) {
        User user = getUserById(userId);
        user.setSubscriptionStatus(status);
        userRepository.save(user);
    }

    private String tokenFor(User user) {
        return jwtUtil.generateToken(user.getUsername(), user.getId(), user.getRole());
    }

    private void requireFreeUsername(String username) {
        if (userRepository.findByUsername(username).isPresent()) {
            throw new DuplicateResourceException("The username " + username + " is already taken");
        }
    }

    /** Two people can pass the checks above at the same moment. The database then stops the second one. */
    private User saveUnique(User user) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateResourceException("This username or email is already taken");
        }
    }
}
