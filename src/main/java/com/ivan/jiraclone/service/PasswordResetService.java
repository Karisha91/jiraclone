package com.ivan.jiraclone.service;


import com.ivan.jiraclone.Repository.PasswordResetTokenRepository;
import com.ivan.jiraclone.exception.BadRequestException;
import com.ivan.jiraclone.exception.ResourceNotFoundException;
import com.ivan.jiraclone.model.PasswordResetToken;
import com.ivan.jiraclone.model.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Service
public class PasswordResetService {

    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final UserService userService;
    private final JavaMailSender javaMailSender;
    private final PasswordEncoder passwordEncoder;
    private final String frontendUrl;

    public PasswordResetService(PasswordResetTokenRepository passwordResetTokenRepository, UserService userService, JavaMailSender javaMailSender,  PasswordEncoder passwordEncoder,
                                @Value("${app.frontend.url}") String frontendUrl) {
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.userService = userService;
        this.javaMailSender = javaMailSender;
        this.passwordEncoder = passwordEncoder;
        this.frontendUrl = frontendUrl;
    }

    /**
     * Runs in the background, so the answer takes equally long for known and unknown addresses.
     * Otherwise the time it takes to send the email would show who has an account.
     */
    @Async
    public void forgotPassword(String email) {
        User user = userService.findByEmail(email).orElse(null);

        if (user == null || user.isDemo()) {
            return;
        }

        String token = UUID.randomUUID().toString();
        PasswordResetToken passwordResetToken = new PasswordResetToken();
        passwordResetToken.setToken(token);
        passwordResetToken.setUser(user);
        passwordResetToken.setExpiresAt(LocalDateTime.now().plusHours(1));
        passwordResetToken.setUsed(false);
        passwordResetTokenRepository.save(passwordResetToken);
        sendResetEmail(email, token);


    }

    public void sendResetEmail(String email, String token) {


        SimpleMailMessage mailMessage = new SimpleMailMessage();
        mailMessage.setTo(email);
        mailMessage.setSubject("Reset Password Link");
        mailMessage.setText("Click here to reset your password: " + frontendUrl + "/reset-password?token=" + token);
        try {
            javaMailSender.send(mailMessage);
        } catch (MailException e) {
            log.error("Could not send a password reset email", e);
        }

    }

    public void resetPassword(String newPassword, String token) {

        PasswordResetToken passwordResetToken = passwordResetTokenRepository.findByToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Invalid token"));
        User user = passwordResetToken.getUser();
        userService.requireNotDemo(user);
        if (passwordResetToken.isUsed() || passwordResetToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Token is used or is expired");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        passwordResetToken.setUsed(true);
        passwordResetTokenRepository.save(passwordResetToken);
        userService.saveUser(user);

    }
}