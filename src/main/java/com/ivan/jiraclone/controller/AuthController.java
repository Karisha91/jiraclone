package com.ivan.jiraclone.controller;


import com.ivan.jiraclone.dto.AuthRequest;
import com.ivan.jiraclone.dto.AuthResponse;
import com.ivan.jiraclone.dto.RegisterRequest;
import com.ivan.jiraclone.model.User;
import com.ivan.jiraclone.security.JwtUtil;
import com.ivan.jiraclone.service.DemoService;
import com.ivan.jiraclone.service.RateLimitService;
import com.ivan.jiraclone.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final UserService userService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final RateLimitService rateLimitService;
    private final DemoService demoService;

    public AuthController(AuthenticationManager authenticationManager,
                          JwtUtil jwtUtil,
                          UserService userService,
                          BCryptPasswordEncoder passwordEncoder, RateLimitService rateLimitService,
                          DemoService demoService) {
        this.authenticationManager = authenticationManager;
        this.jwtUtil = jwtUtil;
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.rateLimitService = rateLimitService;
        this.demoService = demoService;
    }


    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest regRequest, HttpServletRequest request) {
        if (!rateLimitService.allowRequest(request)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body("Too many register attempts. Please try again later.");
        }
        User user = new User();
        user.setUsername(regRequest.getUsername());
        user.setPassword(passwordEncoder.encode(regRequest.getPassword()));
        user.setEmail(regRequest.getEmail());
        // Never from the request, or anyone could make themselves an admin
        user.setRole("DEVELOPER");
        return ResponseEntity.ok(userService.convertToDTO(userService.createUser(user)));

    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody AuthRequest request, HttpServletRequest httpRequest) {
        if (rateLimitService.allowRequest(httpRequest)) {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getUsername(),
                            request.getPassword()
                    )
            );
            User user = userService.findByUsername(request.getUsername());
            String token = jwtUtil.generateToken(request.getUsername(), user.getId(),user.getRole());
            return ResponseEntity.ok(new AuthResponse(token));
        } else {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body("Too many login attempts. Please try again later.");
        }

    }

    /** Opens the shared demo account. It needs no password, so none has to be published. */
    @PostMapping("/demo")
    public ResponseEntity<?> demo(HttpServletRequest request) {
        if (!rateLimitService.allowRequest(request)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body("Too many login attempts. Please try again later.");
        }
        return ResponseEntity.ok(new AuthResponse(demoService.logIn()));
    }
}
