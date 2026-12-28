package com.ivan.jiraclone.controller;

import com.ivan.jiraclone.service.UserService;
import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.StripeObject;
import com.stripe.model.Subscription;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.function.Consumer;

@Slf4j
@RestController
@RequestMapping("/api/webhooks")
public class StripeWebhookController {


    @Value("${stripe.webhook.secret}")
    private String stripeWebhookSecret;

    private final UserService userService;

    public StripeWebhookController(UserService userService) {
        this.userService = userService;
    }


    @PostMapping("/stripe")
    public ResponseEntity<String> stripeWebhook(@RequestBody String payload,
                                                @RequestHeader("Stripe-Signature") String sigHeader)
            throws EventDataObjectDeserializationException {
        Event event;
        try {
            event = Webhook.constructEvent(payload, sigHeader, stripeWebhookSecret);
        } catch (SignatureVerificationException e) {
            return ResponseEntity.badRequest().body("Invalid signature");
        }

        switch (event.getType()) {
            case "checkout.session.completed" ->
                    forUser(event, ((Session) dataObject(event)).getMetadata(), userService::upgradeToPremium);
            case "customer.subscription.deleted" ->
                    forUser(event, ((Subscription) dataObject(event)).getMetadata(), userService::endPremium);
            default -> { }
        }

        return ResponseEntity.ok("Received");
    }

    /** CheckoutService puts our user id on the checkout session and on the subscription. */
    private void forUser(Event event, Map<String, String> metadata, Consumer<Long> action) {
        String userId = metadata == null ? null : metadata.get("userId");
        if (userId == null) {
            // Subscriptions from before the id was put on them. Stripe would repeat the event if we answered with an error.
            log.warn("Stripe event {} ({}) has no userId, change this user by hand", event.getId(), event.getType());
            return;
        }
        action.accept(Long.valueOf(userId));
    }

    /** getObject() is empty when the Stripe account uses another API version than this library. */
    private StripeObject dataObject(Event event) throws EventDataObjectDeserializationException {
        var deserializer = event.getDataObjectDeserializer();
        return deserializer.getObject().isPresent() ? deserializer.getObject().get() : deserializer.deserializeUnsafe();
    }
}
