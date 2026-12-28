package com.ivan.jiraclone;

import com.fasterxml.jackson.databind.JsonNode;
import com.ivan.jiraclone.service.DemoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mail.SimpleMailMessage;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Visitors share one account: they may work in it, but not change the account itself. */
class DemoIntegrationTest extends IntegrationTest {

    @Autowired
    DemoService demoService;

    private Person demo;

    @BeforeEach
    void setUp() {
        demoService.reset();
        demo = openDemo();
    }

    private Person openDemo() {
        Answer answer = post(null, "/api/auth/demo", null);
        assertEquals(200, answer.status(), answer.text());
        String token = answer.json().get("token").asText();
        JsonNode account = callWithToken(token, HttpMethod.GET, "/api/users/me", null).json();
        return new Person(account.get("id").asLong(), account.get("username").asText(), token);
    }

    private JsonNode workspace() {
        JsonNode workspaces = get(demo, "/api/workspace").json();
        assertEquals(1, workspaces.size());
        return workspaces.get(0);
    }

    private int issues() {
        return get(demo, "/api/issues").json().size();
    }

    private Map<String, Object> account() {
        return db.queryForMap("select username, email, password, avatar_url, role from users where id = ?", demo.id());
    }

    private void assertRefused(Answer answer) {
        assertEquals(403, answer.status(), answer.text());
        assertTrue(answer.text().startsWith("The demo account is shared"), answer.text());
    }

    @Test
    void oneClickOpensAProjectWithIssuesPeopleAndComments() {
        assertEquals("DEVELOPER", account().get("role"));
        assertTrue(get(demo, "/api/users/me").json().get("demo").asBoolean());
        assertEquals(2, workspace().get("members").size());
        assertEquals(1, workspace().get("projects").size());
        assertEquals(12, issues());
        assertEquals(8, get(demo, "/api/comments").json().size());
        assertEquals(403, get(demo, "/api/audit-logs").status());
    }

    @Test
    void thePasswordCannotBeChanged() {
        Map<String, Object> before = account();
        assertRefused(put(demo, "/api/users/me/change-password", Map.of("oldPassword", "demo", "newPassword", "stolen")));
        assertEquals(before, account());
    }

    @Test
    void theUsernameCannotBeChanged() {
        Map<String, Object> before = account();
        assertRefused(put(demo, "/api/users/me/username", "stolen"));
        assertEquals(before, account());
    }

    @Test
    void thePictureCannotBeChanged() {
        Map<String, Object> before = account();
        assertRefused(upload(demo));
        verify(cloudinary, never()).uploader();
        assertEquals(before, account());
    }

    @Test
    void theAccountCannotBeDeleted() {
        // Without a workspace, because that alone would already refuse it
        assertEquals(200, delete(demo, "/api/workspace/" + workspace().get("id").asLong()).status());
        assertRefused(delete(demo, "/api/users/me"));
        assertEquals(1, count("users", "id = ?", demo.id()));
    }

    @Test
    void aResetLinkCannotChangeThePasswordEither() {
        Map<String, Object> before = account();
        assertEquals(200, post(null, "/api/auth/forgot-password", Map.of("email", before.get("email"))).status());
        verify(mailSender, after(500).never()).send(any(SimpleMailMessage.class));
        assertEquals(0, count("password_reset_tokens", "user_id = ?", demo.id()));

        db.update("insert into password_reset_tokens (token, used, expires_at, user_id) values ('demo-token', false, now() + interval '1 day', ?)", demo.id());
        assertRefused(post(null, "/api/auth/reset-password", Map.of("token", "demo-token", "newPassword", "stolen")));
        assertEquals(before, account());
    }

    @Test
    void theResetRemovesWhatVisitorsMadeAndNothingElse() {
        Person alice = newPerson("alice");
        long alicesWorkspace = newWorkspace(alice);
        long alicesIssue = newIssue(alice, newProject(alice, alicesWorkspace));
        addMember(alice, alicesWorkspace, demo);
        long demoWorkspace = workspaceIdOwnedByDemo();
        addMember(demo, demoWorkspace, alice);
        newWorkspace(demo);

        demoService.reset();

        assertEquals("Corner Bakery", workspace().get("name").asText());
        assertEquals(12, issues());
        assertEquals(200, get(alice, "/api/issues/" + alicesIssue).status());
        assertEquals(1, get(alice, "/api/workspace").json().size(), "Alice keeps her own workspace and leaves the demo");
        assertEquals(3, count("users", "demo"));
        assertEquals(200, get(demo, "/api/users/me").status(), "An open login stays");
    }

    private long workspaceIdOwnedByDemo() {
        return db.queryForObject("select id from workspace where demo and owner_id = ?", Long.class, demo.id());
    }

    @Test
    void openingTheDemoKeepsTheWorkOfTheOtherVisitors() {
        long id = workspace().get("id").asLong();
        openDemo();
        assertEquals(id, workspace().get("id").asLong());
    }

    @Test
    void openingTheDemoFillsItAgainWhenItIsEmptyOrTheServerSleptThroughTheNight() {
        long first = workspace().get("id").asLong();
        assertEquals(200, delete(demo, "/api/projects/" + workspace().get("projects").get(0).get("id").asLong()).status());
        openDemo();
        long second = workspace().get("id").asLong();
        assertNotEquals(first, second);
        assertEquals(12, issues());

        db.update("update workspace set created_at = created_at - interval '1 day' where id = ?", second);
        openDemo();
        assertNotEquals(second, workspace().get("id").asLong());
    }
}
