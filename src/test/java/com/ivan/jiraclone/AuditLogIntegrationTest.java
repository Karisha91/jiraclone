package com.ivan.jiraclone;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** All tests share one log, so each one searches for a name that nothing else has. */
class AuditLogIntegrationTest extends IntegrationTest {

    private Person admin;
    private Person ana;
    private long projectId;
    private String word;

    @BeforeEach
    void setUp() {
        Person person = newPerson("admin");
        db.update("update users set role = 'ADMIN' where id = ?", person.id());
        admin = new Person(person.id(), person.username(), login(person.username(), "secret").json().get("token").asText());
        ana = newPerson("ana");
        projectId = newProject(ana, newWorkspace(ana));
        word = "w" + UUID.randomUUID().toString().substring(0, 8);
    }

    private long issue(String title) {
        return createIssue(ana, projectId, title, "TO_DO", "LOW").id();
    }

    private JsonNode logs(String query, Object... values) {
        // Values go in as variables, so that signs such as % are sent as they are
        var answer = http.exchange("/api/audit-logs?" + query, HttpMethod.GET, withLogin(admin), String.class, values);
        assertEquals(200, answer.getStatusCode().value(), answer.getBody());
        return new Answer(200, answer.getBody()).json();
    }

    private static HttpEntity<Void> withLogin(Person person) {
        var headers = new HttpHeaders();
        headers.setBearerAuth(person.token());
        return new HttpEntity<>(headers);
    }

    private static List<String> values(JsonNode page, String field) {
        return page.get("content").findValuesAsText(field);
    }

    @Test
    void comesInPagesNewestFirst() {
        for (int i = 1; i <= 3; i++) {
            issue(word + " " + i);
        }
        JsonNode first = logs("search={s}&size=2", word);
        assertEquals(List.of(word + " 3", word + " 2"), values(first, "entityName"));
        assertEquals(3, first.get("totalElements").asInt());
        assertEquals(2, first.get("totalPages").asInt());
        assertEquals(List.of(word + " 1"), values(logs("search={s}&size=2&page=1", word), "entityName"));

        Instant time = Instant.parse(first.get("content").get(0).get("occurredAt").asText());
        assertTrue(Duration.between(time, Instant.now()).abs().toMinutes() < 5, "An exact moment, not the clock of the server");
    }

    @Test
    void neverSendsTheWholeLogAtOnce() {
        assertEquals(100, logs("size=1000000").get("size").asInt());
        assertEquals(1, logs("size=0&page=-1").get("size").asInt());
    }

    @Test
    void canBeFilteredByTypeAndTheTypeAndTheSearchWorkTogether() {
        long issueId = issue(word);
        long commentId = post(ana, "/api/comments", Map.of("content", "Text", "issueId", issueId)).id();
        assertEquals(200, delete(ana, "/api/comments/" + commentId).status());
        put(ana, "/api/projects/" + projectId, Map.of("projectName", word, "description", ""));

        assertEquals(List.of("PROJECT_UPDATED", "COMMENT_DELETED", "COMMENT_CREATED", "ISSUE_CREATED"), values(logs("search={s}", word), "action"));
        assertEquals(List.of("COMMENT_DELETED", "COMMENT_CREATED"), values(logs("type=COMMENT&search={s}", word), "action"));
        assertEquals(List.of("ISSUE_CREATED"), values(logs("type=ISSUE&search={s}", word), "action"));
        assertEquals(List.of("PROJECT_UPDATED"), values(logs("type=PROJECT&search={s}", word), "action"));
        assertEquals(List.of(), values(logs("type=ROLE&search={s}", word), "action"));
        assertEquals(400, get(admin, "/api/audit-logs?type=NOPE").status());
    }

    @Test
    void aCommentIsLoggedWithItsIssue() {
        long issueId = issue(word);
        post(ana, "/api/comments", Map.of("content", "Text", "issueId", issueId)).id();
        JsonNode entry = logs("type=COMMENT&search={s}", word).get("content").get(0);
        assertEquals(ana.username(), entry.get("username").asText());
        assertEquals(word, entry.get("entityName").asText());
        assertEquals(issueId, entry.get("entityId").asLong());
    }

    @Test
    void searchesTheUserTheItemTheActionAndTheId() {
        long issueId = issue("Rebuild " + word + " 100%_done");
        assertEquals(1, logs("search={s}", " " + word.toUpperCase() + " ").get("totalElements").asInt());
        assertEquals(List.of("ISSUE_CREATED", "PROJECT_CREATED"), values(logs("search={s}", ana.username()), "action"));
        assertEquals("ISSUE_CREATED", values(logs("search={s}&size=1", "issue created"), "action").get(0));
        assertTrue(values(logs("type=ISSUE&search={s}", String.valueOf(issueId)), "entityId").contains(String.valueOf(issueId)));
        // Signs that mean something to the database are ordinary signs here
        assertEquals(1, logs("search={s}", word + " 100%_").get("totalElements").asInt());
        assertEquals(0, logs("search={s}", word + "%done").get("totalElements").asInt());
        assertEquals(0, logs("search={s}", word + "\\").get("totalElements").asInt());
    }

    @Test
    void isOnlyForAdmins() {
        assertEquals(403, get(ana, "/api/audit-logs").status());
        assertEquals(401, get(null, "/api/audit-logs").status());
    }
}
