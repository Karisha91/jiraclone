package com.ivan.jiraclone;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.SimpleMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class WebSocketIntegrationTest extends IntegrationTest {

    @LocalServerPort
    int port;

    private WebSocketStompClient client;
    private final BlockingQueue<String> received = new LinkedBlockingQueue<>();
    private final CompletableFuture<Void> closedByServer = new CompletableFuture<>();

    @BeforeEach
    void setUp() {
        client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new SimpleMessageConverter());
    }

    @AfterEach
    void tearDown() {
        client.stop();
    }

    private StompSession connect(String token) throws Exception {
        StompHeaders headers = new StompHeaders();
        if (token != null) {
            headers.add("Authorization", "Bearer " + token);
        }
        return client.connectAsync("ws://localhost:" + port + "/ws/websocket", new WebSocketHttpHeaders(), headers,
                new StompSessionHandlerAdapter() {
                    @Override
                    public void handleTransportError(StompSession session, Throwable exception) {
                        closedByServer.complete(null);
                    }
                }).get(5, TimeUnit.SECONDS);
    }

    private void subscribe(StompSession session, String destination) {
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add(new String((byte[]) payload, StandardCharsets.UTF_8));
            }
        });
    }

    @Test
    void connectingNeedsALogin() {
        assertThrows(ExecutionException.class, () -> connect(null));
        assertThrows(ExecutionException.class, () -> connect("nonsense"));
    }

    @Test
    void youReceiveYourOwnNotifications() throws Exception {
        Person alice = newPerson("alice"), bob = newPerson("bob");
        StompSession session = connect(bob.token());
        subscribe(session, "/queue/notifications/" + bob.id());
        Thread.sleep(300); // the server does not confirm a subscription
        addMember(alice, newWorkspace(alice), bob);

        String message = received.poll(5, TimeUnit.SECONDS);
        assertNotNull(message);
        assertTrue(message.contains(alice.username() + " added you to"), message);
        assertTrue(message.matches(".*\"createdAt\":\"[^\"]+Z\".*"), message);
    }

    @Test
    void listeningToSomeoneElseEndsTheConnection() throws Exception {
        Person alice = newPerson("alice"), bob = newPerson("bob");
        subscribe(connect(bob.token()), "/queue/notifications/" + alice.id());
        closedByServer.get(5, TimeUnit.SECONDS);
    }

    @Test
    void aPatternThatMatchesEveryoneEndsTheConnection() throws Exception {
        subscribe(connect(newPerson("bob").token()), "/queue/notifications/*");
        closedByServer.get(5, TimeUnit.SECONDS);
    }

    @Test
    void sendingAFalseNotificationEndsTheConnection() throws Exception {
        Person alice = newPerson("alice"), bob = newPerson("bob");
        connect(bob.token()).send("/queue/notifications/" + alice.id(), "false".getBytes(StandardCharsets.UTF_8));
        closedByServer.get(5, TimeUnit.SECONDS);
    }
}
