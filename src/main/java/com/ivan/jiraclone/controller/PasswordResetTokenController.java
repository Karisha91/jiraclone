package com.ivan.jiraclone.controller;


import com.ivan.jiraclone.dto.ForgotPasswordRequest;
import com.ivan.jiraclone.dto.ResetPasswordRequest;
import com.ivan.jiraclone.service.PasswordResetService;
import com.ivan.jiraclone.service.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class PasswordResetTokenController {


    private final PasswordResetService  passwordResetService;
    private final RateLimitService rateLimitService;

    public PasswordResetTokenController(PasswordResetService passwordResetService, RateLimitService rateLimitService) {
        this.passwordResetService = passwordResetService;
        this.rateLimitService = rateLimitService;

    }

    @PostMapping("/forgot-password")
    public ResponseEntity<?> requestPasswordReset(@Valid @RequestBody ForgotPasswordRequest  forgotPasswordRequest,
                                                  HttpServletRequest request) {
        if (!rateLimitService.allowRequest(request) || !rateLimitService.allowPasswordReset(forgotPasswordRequest.getEmail())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body("Too many requests. Please try again later.");
        }
        passwordResetService.forgotPassword(forgotPasswordRequest.getEmail());
        // The same answer whether the account exists or not
        return ResponseEntity.ok("If that address has an account, a link is on its way.");
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@Valid @RequestBody ResetPasswordRequest resetPasswordRequest) {
        passwordResetService.resetPassword(resetPasswordRequest.getNewPassword(),  resetPasswordRequest.getToken());
        return ResponseEntity.ok("Password has been successfully reset");
    }

}
