package com.ivan.jiraclone.security;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.List;

/**
 * A browser cannot send an Authorization header when it opens a WebSocket, so /ws itself is open.
 * The login token comes with the STOMP CONNECT message instead, and is checked here.
 * After that a client may only listen to its own notifications. It may not send anything.
 */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {

    private final JwtUtil jwtUtil;
    private final CustomUserDetailsService userDetailsService;

    public StompAuthInterceptor(JwtUtil jwtUtil, CustomUserDetailsService userDetailsService) {
        this.jwtUtil = jwtUtil;
        this.userDetailsService = userDetailsService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message; // a heartbeat
        }
        StompCommand command = accessor.getCommand();
        switch (command) {
            case CONNECT, STOMP -> accessor.setUser(authenticate(accessor.getFirstNativeHeader("Authorization")));
            case SUBSCRIBE -> checkSubscription(accessor.getUser(), accessor.getDestination());
            case UNSUBSCRIBE, DISCONNECT -> { }
            default -> throw new AccessDeniedException("Not allowed");
        }
        return message;
    }

    private Principal authenticate(String header) {
        if (header == null || !header.startsWith("Bearer ")) {
            throw new AccessDeniedException("Log in first");
        }
        Long userId = jwtUtil.extractUserId(header.substring(7));
        userDetailsService.loadUserById(userId);
        return new UsernamePasswordAuthenticationToken(String.valueOf(userId), null, List.of());
    }

    private void checkSubscription(Principal user, String destination) {
        if (user == null || !("/queue/notifications/" + user.getName()).equals(destination)) {
            throw new AccessDeniedException("Not allowed");
        }
    }
}
