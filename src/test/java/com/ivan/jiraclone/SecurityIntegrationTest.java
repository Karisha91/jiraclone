package com.ivan.jiraclone;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Alice owns a workspace. Bob has an account, but nothing to do with it. */
class SecurityIntegrationTest extends IntegrationTest {

    private Person alice;
    private Person bob;
    private long workspaceId;
    private long projectId;
    private long issueId;
    private long commentId;

    @BeforeEach
    void setUp() {
        alice = newPerson("alice");
        bob = newPerson("bob");
        workspaceId = newWorkspace(alice);
        projectId = newProject(alice, workspaceId);
        issueId = newIssue(alice, projectId);
        commentId = post(alice, "/api/comments", Map.of("content", "Comment", "issueId", issueId)).id();
    }

    // 1. Taking over an account

    @Test
    void nobodyCanChangeAnotherAccount() {
        String url = "/api/users/" + alice.id();
        assertEquals(404, put(bob, url + "/change-password", Map.of("oldPassword", "secret", "newPassword", "stolen")).status());
        assertEquals(404, put(bob, url + "/username", "stolen").status());
        assertEquals(404, post(bob, url + "/upload", null).status());
        assertEquals(405, delete(bob, url).status());

        assertEquals(200, login(alice.username(), "secret").status());
        assertEquals(200, get(alice, "/api/workspace/" + workspaceId).status());
    }

    @Test
    void changingThePasswordNeedsTheOldOne() {
        String url = "/api/users/me/change-password";
        assertEquals(400, put(bob, url, Map.of("newPassword", "new")).status());
        Answer wrong = put(bob, url, Map.of("oldPassword", "wrong", "newPassword", "new"));
        assertEquals(400, wrong.status());
        assertEquals("Old password is incorrect", wrong.text());
        assertEquals(200, login(bob.username(), "secret").status());

        assertEquals(200, put(bob, url, Map.of("oldPassword", "secret", "newPassword", "new")).status());
        assertEquals(401, login(bob.username(), "secret").status());
        assertEquals(200, login(bob.username(), "new").status());
    }

    @Test
    void anOldTokenDoesNotOpenTheAccountOfWhoeverTakesTheUsernameNext() {
        assertEquals(200, put(bob, "/api/users/me/username", bob.username() + "-renamed").status());
        long nextId = post(null, "/api/auth/register",
                Map.of("username", bob.username(), "password", "secret", "email", "next-" + bob.username() + "@example.com")).id();

        long idOfOldToken = get(bob, "/api/users/me").id();
        assertEquals(bob.id(), idOfOldToken);
        assertNotEquals(nextId, idOfOldToken);
    }

    @Test
    void aUsernameThatIsTakenIsRefused() {
        assertEquals(409, put(bob, "/api/users/me/username", alice.username()).status());
        assertEquals(400, put(bob, "/api/users/me/username", "  ").status());
    }

    @Test
    void deletingAnAccountOnlyDeletesYourOwn() {
        addMember(alice, workspaceId, bob);
        long bobsIssue = newIssue(bob, projectId);
        post(bob, "/api/comments", Map.of("content", "From Bob", "issueId", issueId)).id();
        put(alice, "/api/issues/" + issueId + "/assign", Map.of("assigneeId", bob.id()));

        assertEquals(409, delete(alice, "/api/users/me").status(), "Alice still owns a workspace");
        assertEquals(200, delete(bob, "/api/users/me").status());

        assertEquals(401, get(bob, "/api/workspace").status());
        assertEquals(200, get(alice, "/api/issues/" + bobsIssue).status(), "The issue stays, without a reporter");
    }

    // 2. Becoming an admin

    @Test
    void registeringAsAdminGivesADeveloper() {
        String name = "mallory-" + alice.username();
        post(null, "/api/auth/register", Map.of("username", name, "password", "secret", "email", name + "@example.com", "role", "ADMIN")).id();
        assertEquals("DEVELOPER", db.queryForObject("select role from users where username = ?", String.class, name));
    }

    // 3. Password hashes and emails

    @Test
    void otherPeoplesEmailAndPasswordAreNeverSent() {
        String name = "carol-" + alice.username();
        Answer registered = post(null, "/api/auth/register", Map.of("username", name, "password", "secret", "email", name + "@example.com"));
        for (Answer answer : List.of(registered, get(bob, "/api/users"), get(bob, "/api/users/" + alice.id()), get(bob, "/api/users/developers"))) {
            assertEquals(200, answer.status());
            assertFalse(answer.text().contains("password"), answer.text());
            assertFalse(answer.text().contains("$2a$"), answer.text());
            assertFalse(answer.text().contains("@example.com"), answer.text());
        }
        assertFalse(get(alice, "/api/users/me").text().contains("$2a$"));
    }

    // 4. Workspaces of other people

    private record Request(HttpMethod method, String url, Object body) {
    }

    private List<Request> everythingOfAlice() {
        Map<String, Object> workspace = Map.of("name", "Stolen", "description", "Stolen");
        Map<String, Object> project = Map.of("projectName", "Stolen", "description", "Stolen", "workspaceId", workspaceId);
        Map<String, Object> issue = Map.of("title", "Stolen", "description", "Stolen", "status", "DONE", "priority", "LOW", "projectId", projectId);
        String w = "/api/workspace/" + workspaceId, p = "/api/projects/" + projectId, i = "/api/issues/" + issueId;
        return List.of(
                new Request(HttpMethod.GET, w, null),
                new Request(HttpMethod.PUT, w, workspace),
                new Request(HttpMethod.GET, w + "/projects", null),
                new Request(HttpMethod.GET, w + "/issues", null),
                new Request(HttpMethod.POST, w + "/members", Map.of("username", bob.username())),
                new Request(HttpMethod.DELETE, w + "/members", Map.of("username", alice.username())),
                new Request(HttpMethod.GET, p, null),
                new Request(HttpMethod.PUT, p, project),
                new Request(HttpMethod.POST, "/api/projects", project),
                new Request(HttpMethod.GET, "/api/issues/project/" + projectId, null),
                new Request(HttpMethod.GET, "/api/issues/project/" + projectId + "/status/TO_DO", null),
                new Request(HttpMethod.GET, "/api/issues/" + projectId + "/board", null),
                new Request(HttpMethod.POST, "/api/issues", issue),
                new Request(HttpMethod.GET, i, null),
                new Request(HttpMethod.PUT, i, issue),
                new Request(HttpMethod.PUT, i + "/assign", Map.of("assigneeId", bob.id())),
                new Request(HttpMethod.PATCH, i + "/move", Map.of("status", "DONE", "position", 1)),
                new Request(HttpMethod.GET, "/api/comments/" + issueId, null),
                new Request(HttpMethod.POST, "/api/comments", Map.of("content", "Stolen", "issueId", issueId)),
                new Request(HttpMethod.DELETE, "/api/comments/" + commentId, null),
                new Request(HttpMethod.DELETE, i, null),
                new Request(HttpMethod.DELETE, p, null),
                new Request(HttpMethod.DELETE, w, null));
    }

    @TestFactory
    Stream<DynamicTest> anOutsiderGets404ForEverything() {
        return everythingOfAlice().stream().map(r -> DynamicTest.dynamicTest(r.method() + " " + r.url(),
                () -> assertEquals(404, call(bob, r.method(), r.url(), r.body()).status())));
    }

    @TestFactory
    Stream<DynamicTest> anAdminFromOutsideGets404ForEverything() {
        db.update("update users set role = 'ADMIN' where id = ?", bob.id());
        return anOutsiderGets404ForEverything();
    }

    @TestFactory
    Stream<DynamicTest> withoutALoginEverythingIs401() {
        return everythingOfAlice().stream().map(r -> DynamicTest.dynamicTest(r.method() + " " + r.url(),
                () -> assertEquals(401, call(null, r.method(), r.url(), r.body()).status())));
    }

    @Test
    void listsOnlyHoldWhatYouMaySee() {
        put(alice, "/api/issues/" + issueId + "/assign", Map.of("assigneeId", alice.id()));
        for (String url : List.of("/api/issues", "/api/issues/status/TO_DO", "/api/issues/assignee/" + alice.id(), "/api/comments", "/api/workspace")) {
            assertEquals(0, get(bob, url).json().size(), url);
            assertEquals(1, get(alice, url).json().size(), url);
        }
    }

    @Test
    void aMemberCanWorkButNotManage() {
        addMember(alice, workspaceId, bob);
        assertEquals(200, get(bob, "/api/workspace/" + workspaceId).status());
        long bobsIssue = newIssue(bob, projectId);
        assertEquals(1, get(bob, "/api/workspace").json().size());

        assertEquals(403, delete(bob, "/api/issues/" + bobsIssue).status());
        assertEquals(403, delete(bob, "/api/projects/" + projectId).status());
        assertEquals(403, post(bob, "/api/projects", Map.of("projectName", "Project", "workspaceId", workspaceId)).status());
        Answer refused = delete(bob, "/api/workspace/" + workspaceId);
        assertEquals(403, refused.status());
        assertEquals("Only the owner of the workspace can do this", refused.text());
    }

    @Test
    void anAdminWhoIsAMemberCanManageProjects() {
        addMember(alice, workspaceId, bob);
        db.update("update users set role = 'ADMIN' where id = ?", bob.id());
        long project = newProject(bob, workspaceId);
        assertEquals(200, delete(bob, "/api/projects/" + project).status());
        assertEquals(403, delete(bob, "/api/workspace/" + workspaceId).status());
    }

    @Test
    void someoneWhoWasRemovedLosesAccess() {
        addMember(alice, workspaceId, bob);
        call(alice, HttpMethod.DELETE, "/api/workspace/" + workspaceId + "/members", Map.of("username", bob.username()));
        assertEquals(404, get(bob, "/api/issues/" + issueId).status());
    }

    @Test
    void onlyMembersCanBeAssigned() {
        String url = "/api/issues/" + issueId + "/assign";
        assertEquals(400, put(alice, url, Map.of("assigneeId", bob.id())).status());
        addMember(alice, workspaceId, bob);
        assertEquals(200, put(alice, url, Map.of("assigneeId", bob.id())).status());
    }

    // Other points

    @Test
    void theReporterIsWhoeverIsLoggedIn() {
        Answer issue = post(alice, "/api/issues", Map.of("title", "Issue", "status", "TO_DO", "priority", "LOW",
                "projectId", projectId, "reporterId", bob.id()));
        assertEquals(alice.username(), issue.json().get("reporterUsername").asText());
    }

    @Test
    void anIssueWithoutADescriptionCanBeChanged() {
        long id = post(alice, "/api/issues", Map.of("title", "Issue", "status", "TO_DO", "priority", "LOW",
                "projectId", projectId)).json().get("id").asLong();
        Answer changed = put(alice, "/api/issues/" + id, Map.of("title", "Issue", "description", "", "status", "DONE", "priority", "LOW"));
        assertEquals(200, changed.status());
        assertEquals("DONE", changed.json().get("status").asText());
    }

    @Test
    void notificationsBelongToOnePerson() {
        addMember(alice, workspaceId, bob);
        var bobs = get(bob, "/api/notifications").json();
        assertEquals(1, bobs.size());
        assertEquals(workspaceId, bobs.get(0).get("workspaceId").asLong());
        Instant createdAt = Instant.parse(bobs.get(0).get("createdAt").asText());
        assertTrue(Duration.between(createdAt, Instant.now()).abs().toMinutes() < 1, "Created just now, not " + createdAt);
        assertEquals(0, get(alice, "/api/notifications").json().size());

        String url = "/api/notifications/" + bobs.get(0).get("id").asLong() + "/read";
        assertEquals(404, put(alice, url, null).status());
        assertFalse(get(bob, "/api/notifications").json().get(0).get("isRead").asBoolean());
        assertEquals(200, put(bob, url, null).status());
        assertTrue(get(bob, "/api/notifications").json().get(0).get("isRead").asBoolean());
    }

    @Test
    void badTokensGive401() {
        var ourKey = Keys.hmacShaKeyFor("only-for-tests-only-for-tests-only-for-tests".getBytes(StandardCharsets.UTF_8));
        var otherKey = Keys.hmacShaKeyFor("somebody-elses-key-somebody-elses-key-1234".getBytes(StandardCharsets.UTF_8));
        Date past = new Date(System.currentTimeMillis() - 1000), future = new Date(System.currentTimeMillis() + 60_000);
        String expired = Jwts.builder().setSubject(alice.username()).claim("userId", alice.id()).setExpiration(past).signWith(ourKey).compact();
        String forged = Jwts.builder().setSubject(alice.username()).claim("userId", alice.id()).setExpiration(future).signWith(otherKey).compact();
        for (String token : List.of(expired, forged, "nonsense")) {
            assertEquals(401, callWithToken(token, HttpMethod.GET, "/api/workspace", null).status());
        }
    }

    @Test
    void otherErrorsAreNotShownAsAnEndedLogin() {
        assertEquals(404, get(alice, "/api/does-not-exist").status());
        assertEquals(403, get(alice, "/api/audit-logs").status());
        assertEquals(400, post(alice, "/api/issues", Map.of("title", "")).status());
    }

    @Test
    void onlyOurOwnSiteMayCallTheApiFromABrowser() {
        assertEquals("http://localhost:5173", preflight("http://localhost:5173").getHeaders().getAccessControlAllowOrigin());
        assertEquals(403, preflight("https://somebody-else.vercel.app").getStatusCode().value());
    }

    private ResponseEntity<String> preflight(String origin) {
        HttpHeaders headers = new HttpHeaders();
        headers.setOrigin(origin);
        headers.setAccessControlRequestMethod(HttpMethod.PATCH);
        return http.exchange("/api/workspace", HttpMethod.OPTIONS, new HttpEntity<>(headers), String.class);
    }
}
