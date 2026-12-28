package com.ivan.jiraclone;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CommentAndWorkspaceIntegrationTest extends IntegrationTest {

    private Person ana;
    private long workspaceId;
    private long issueId;

    @BeforeEach
    void setUp() {
        ana = newPerson("ana");
        workspaceId = newWorkspace(ana);
        issueId = newIssue(ana, newProject(ana, workspaceId));
    }

    private Answer comment(String text) {
        return post(ana, "/api/comments", Map.of("content", text, "issueId", issueId));
    }

    private static List<String> texts(JsonNode comments) {
        List<String> texts = new ArrayList<>();
        comments.forEach(comment -> texts.add(comment.get("content").asText()));
        return texts;
    }

    /** Without a time zone this cannot be read as an exact moment, and the test fails. */
    private static void assertJustNow(JsonNode time) {
        Instant moment = Instant.parse(time.asText());
        assertTrue(Duration.between(moment, Instant.now()).abs().toMinutes() < 1, "Just now, not " + moment);
    }

    @Test
    void commentsComeOldestFirst() {
        long first = comment("1").id();
        long second = comment("2").id();
        comment("3");
        // PostgreSQL moves a changed row to the end, so without an order these two would come last
        db.update("update comments set content = '2' where id = ?", second);
        db.update("update comments set content = '1' where id = ?", first);

        assertEquals(List.of("1", "2", "3"), texts(get(ana, "/api/comments/" + issueId).json().get("content")));
        assertEquals(List.of("1", "2"), texts(get(ana, "/api/comments/" + issueId + "?size=2").json().get("content")));
        assertEquals(List.of("3"), texts(get(ana, "/api/comments/" + issueId + "?size=2&page=1").json().get("content")));
        assertEquals(List.of("1", "2", "3"), texts(get(ana, "/api/comments").json()));
    }

    @Test
    void commentsFromTheSameMomentKeepTheirOrder() {
        List.of("1", "2", "3").forEach(this::comment);
        db.update("update comments set created_at = now()::timestamp where issue_id = ?", issueId);
        db.update("update comments set content = '1' where issue_id = ? and content = '1'", issueId);

        assertEquals(List.of("1", "2", "3"), texts(get(ana, "/api/comments/" + issueId).json().get("content")));
    }

    @Test
    void theTimeOfACommentIsAnExactMoment() {
        assertJustNow(comment("Text").json().get("createdAt"));
        assertJustNow(get(ana, "/api/comments/" + issueId).json().get("content").get(0).get("createdAt"));
        assertJustNow(get(ana, "/api/comments").json().get(0).get("createdAt"));
    }

    @Test
    void theTimeOfAWorkspaceIsAnExactMoment() {
        assertJustNow(post(ana, "/api/workspace", Map.of("name", "Second", "description", "Text")).json().get("createdAt"));
        assertJustNow(get(ana, "/api/workspace/" + workspaceId).json().get("createdAt"));
        assertJustNow(get(ana, "/api/workspace").json().get(0).get("createdAt"));
    }

    @Test
    void theOwnerHasAPictureToo() {
        db.update("update users set avatar_url = 'https://example.com/ana.png' where id = ?", ana.id());
        assertEquals("https://example.com/ana.png",
                get(ana, "/api/workspace/" + workspaceId).json().get("owner").get("avatarUrl").asText());
    }
}
