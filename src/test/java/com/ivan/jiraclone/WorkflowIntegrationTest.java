package com.ivan.jiraclone;

import com.fasterxml.jackson.databind.JsonNode;
import com.stripe.net.Webhook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.beans.factory.annotation.Value;

import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WorkflowIntegrationTest extends IntegrationTest {

    @Value("${stripe.webhook.secret}")
    String webhookSecret;

    @Test
    void aNewVisitorCanMakeEverythingAndDeleteItAgain() {
        Person visitor = newPerson("visitor");
        long workspace = newWorkspace(visitor);
        long project = newProject(visitor, workspace);
        long issue = newIssue(visitor, project);

        assertEquals(200, delete(visitor, "/api/issues/" + issue).status());
        assertEquals(200, delete(visitor, "/api/projects/" + project).status());
        assertEquals(200, delete(visitor, "/api/workspace/" + workspace).status());
        assertEquals(0, get(visitor, "/api/workspace").json().size());
    }

    @Test
    void aNewIssueGoesToTheEndOfItsColumn() {
        Person owner = newPerson("owner");
        long workspace = newWorkspace(owner), project = newProject(owner, workspace), other = newProject(owner, workspace);

        assertEquals(1000, createIssue(owner, project, "First", "TO_DO", "LOW").json().get("position").asDouble());
        long second = createIssue(owner, project, "Second", "TO_DO", "LOW").id();
        assertEquals(1000, createIssue(owner, project, "Other column", "DONE", "LOW").json().get("position").asDouble());
        assertEquals(1000, createIssue(owner, other, "Other project", "TO_DO", "LOW").json().get("position").asDouble());

        call(owner, HttpMethod.PATCH, "/api/issues/" + second + "/move", Map.of("status", "TO_DO", "position", 4500));
        assertEquals(5500, createIssue(owner, project, "Last", "TO_DO", "LOW").json().get("position").asDouble());
    }

    /** An issue with a comment and a notification, and one with neither. */
    private long fill(Person owner, Person member, long project) {
        long issue = newIssue(owner, project);
        newIssue(owner, project);
        post(member, "/api/comments", Map.of("content", "Comment", "issueId", issue)).id();
        assertEquals(200, put(owner, "/api/issues/" + issue + "/assign", Map.of("assigneeId", member.id())).status());
        return issue;
    }

    @Test
    void deletingTakesEverythingUnderneathAndNothingElse() {
        Person owner = newPerson("owner"), member = newPerson("member");
        long workspace = newWorkspace(owner), otherWorkspace = newWorkspace(owner);
        addMember(owner, workspace, member);
        addMember(owner, otherWorkspace, member);
        long first = newProject(owner, workspace), second = newProject(owner, workspace), elsewhere = newProject(owner, otherWorkspace);
        long firstIssue = fill(owner, member, first);
        fill(owner, member, second);
        long issueElsewhere = fill(owner, member, elsewhere);

        assertEquals(200, delete(owner, "/api/issues/" + firstIssue).status());
        assertEquals(0, count("comments", "issue_id = ?", firstIssue));
        assertEquals(1, count("issues", "project_id = ?", first));

        assertEquals(200, delete(owner, "/api/projects/" + first).status());
        assertEquals(0, count("issues", "project_id = ?", first));
        assertEquals(2, count("issues", "project_id = ?", second));

        assertEquals(200, delete(owner, "/api/workspace/" + workspace).status());
        assertEquals(0, count("projects", "workspace_id = ?", workspace));
        assertEquals(0, count("workspace_members", "workspace_id = ?", workspace));

        assertEquals(1, get(owner, "/api/workspace").json().size());
        assertEquals(1, count("comments", "issue_id = ?", issueElsewhere));
        assertEquals(2, get(member, "/api/notifications").json().size(), "Added to and assigned in the other workspace");
    }

    @Test
    void filtersSearchTheWholeProjectAndNotOnePage() {
        Person owner = newPerson("owner");
        long project = newProject(owner, newWorkspace(owner));
        for (int i = 0; i < 12; i++) {
            createIssue(owner, project, "Issue " + i, "TO_DO", "LOW").id();
        }
        long last = createIssue(owner, project, "Last", "DONE", "HIGH").id();
        put(owner, "/api/issues/" + last + "/assign", Map.of("assigneeId", owner.id()));
        String url = "/api/issues/project/" + project;

        JsonNode firstPage = get(owner, url).json();
        assertEquals(10, firstPage.get("content").size());
        assertEquals(2, firstPage.get("totalPages").asInt());
        for (String filter : List.of("status=DONE", "priority=HIGH", "mine=true", "status=DONE&priority=HIGH&mine=true")) {
            JsonNode page = get(owner, url + "?" + filter).json();
            assertEquals(List.of("Last"), titles(page), filter);
            assertEquals(1, page.get("totalPages").asInt(), filter);
        }
        assertEquals(List.of(), titles(get(owner, url + "?status=TO_DO&mine=true").json()));
    }

    private List<String> titles(JsonNode page) {
        return StreamSupport.stream(page.get("content").spliterator(), false).map(i -> i.get("title").asText()).toList();
    }

    @Test
    void aTakenEmailOrUsernameGives409() {
        Person first = newPerson("first");
        Answer email = post(null, "/api/auth/register", Map.of("username", "new-" + first.username(), "password", "secret",
                "email", first.username() + "@example.com"));
        assertEquals(409, email.status());
        assertEquals("An account with this email already exists", email.text());
        assertEquals(409, post(null, "/api/auth/register", Map.of("username", first.username(), "password", "secret",
                "email", "new-" + first.username() + "@example.com")).status());
    }

    private Answer forgotPassword(String email) {
        return post(null, "/api/auth/forgot-password", Map.of("email", email));
    }

    @Test
    void passwordResetWorksAndLinksToTheFrontend() {
        Person person = newPerson("person");
        assertEquals(200, forgotPassword(person.username() + "@example.com").status());

        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(5000)).send(mail.capture());
        String text = mail.getValue().getText();
        assertTrue(text.contains("http://localhost:5173/reset-password?token="), text);
        String token = text.substring(text.indexOf("token=") + 6);

        assertEquals(200, post(null, "/api/auth/reset-password", Map.of("token", token, "newPassword", "new")).status());
        assertEquals(200, login(person.username(), "new").status());
        assertEquals(400, post(null, "/api/auth/reset-password", Map.of("token", token, "newPassword", "again")).status());
    }

    @Test
    void forgotPasswordDoesNotShowWhoHasAnAccount() {
        Person person = newPerson("person");
        doThrow(new MailSendException("The mail server is down")).when(mailSender).send(any(SimpleMailMessage.class));
        Answer known = forgotPassword(person.username() + "@example.com");
        Answer unknown = forgotPassword("nobody-" + person.username() + "@example.com");
        assertEquals(200, known.status());
        assertEquals(known, unknown);
    }

    @Test
    void forgotPasswordIsLimitedPerAddress() {
        String email = "limit-" + newPerson("person").username() + "@example.com";
        for (int i = 0; i < 3; i++) {
            assertEquals(200, forgotPassword(email).status());
        }
        assertEquals(429, forgotPassword(email).status());
        assertEquals(429, forgotPassword(email.toUpperCase()).status());
    }

    private int stripeEvent(String type, String object, String metadata) throws Exception {
        String payload = """
                {"id": "evt_1", "object": "event", "api_version": "2020-08-27", "type": "%s",
                 "data": {"object": {"id": "x_1", "object": "%s", "metadata": %s}}}""".formatted(type, object, metadata);
        long now = Webhook.Util.getTimeNow();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Stripe-Signature", "t=" + now + ",v1=" + Webhook.Util.computeHmacSha256(webhookSecret, now + "." + payload));
        return http.postForEntity("/api/webhooks/stripe", new HttpEntity<>(payload, headers), String.class).getStatusCode().value();
    }

    private String subscriptionOf(Person person) {
        return get(person, "/api/users/me").json().get("subscriptionStatus").asText();
    }

    @Test
    void stripeStartsAndEndsPremium() throws Exception {
        Person person = newPerson("person");
        String metadata = "{\"userId\": \"" + person.id() + "\"}";
        assertEquals("FREE", subscriptionOf(person));

        assertEquals(200, stripeEvent("checkout.session.completed", "checkout.session", metadata));
        assertEquals("PREMIUM", subscriptionOf(person));
        assertEquals(409, post(person, "/api/checkout", null).status(), "Nobody should pay twice");

        assertEquals(200, stripeEvent("customer.subscription.deleted", "subscription", "{}"));
        assertEquals("PREMIUM", subscriptionOf(person));
        assertEquals(200, stripeEvent("customer.subscription.deleted", "subscription", metadata));
        assertEquals("EXPIRED", subscriptionOf(person));
    }
}
