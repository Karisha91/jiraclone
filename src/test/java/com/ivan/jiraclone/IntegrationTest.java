package com.ivan.jiraclone;

import com.cloudinary.Cloudinary;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Starts the whole app on a random port with its own PostgreSQL, built by the Flyway migrations.
 * The database is real but temporary. It needs no Docker and never touches a local or live database.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class IntegrationTest {

    private static EmbeddedPostgres postgres;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        if (postgres == null) {
            postgres = EmbeddedPostgres.start();
        }
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    record Person(long id, String username, String token) {
    }

    record Answer(int status, String text) {
        JsonNode json() {
            try {
                return new ObjectMapper().readTree(text);
            } catch (IOException e) {
                throw new IllegalStateException("Not JSON: " + text, e);
            }
        }

        long id() {
            assertEquals(200, status, text);
            return json().get("id").asLong();
        }
    }

    @MockitoBean
    JavaMailSender mailSender;
    @MockitoBean
    Cloudinary cloudinary;
    @Autowired
    TestRestTemplate http;
    @Autowired
    JdbcTemplate db;

    Answer call(Person person, HttpMethod method, String url, Object body) {
        return callWithToken(person == null ? null : person.token(), method, url, body);
    }

    Answer callWithToken(String token, HttpMethod method, String url, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Real-IP", UUID.randomUUID().toString()); // so the rate limit does not count all tests as one visitor
        if (token != null) {
            headers.setBearerAuth(token);
        }
        ResponseEntity<String> response = http.exchange(url, method, new HttpEntity<>(body, headers), String.class);
        return new Answer(response.getStatusCode().value(), response.getBody() == null ? "" : response.getBody());
    }

    Answer get(Person person, String url) {
        return call(person, HttpMethod.GET, url, null);
    }

    Answer post(Person person, String url, Object body) {
        return call(person, HttpMethod.POST, url, body);
    }

    Answer put(Person person, String url, Object body) {
        return call(person, HttpMethod.PUT, url, body);
    }

    Answer delete(Person person, String url) {
        return call(person, HttpMethod.DELETE, url, null);
    }

    Answer upload(Person person) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("avatar", new ByteArrayResource("picture".getBytes()) {
            @Override
            public String getFilename() {
                return "picture.png";
            }
        });
        return post(person, "/api/users/me/upload", body);
    }

    /** Registers and logs in someone with a name no other test uses. The password is "secret". */
    Person newPerson(String name) {
        String username = name + "-" + UUID.randomUUID().toString().substring(0, 8);
        long id = post(null, "/api/auth/register",
                Map.of("username", username, "password", "secret", "email", username + "@example.com")).id();
        return new Person(id, username, login(username, "secret").json().get("token").asText());
    }

    Answer login(String username, String password) {
        return post(null, "/api/auth/login", Map.of("username", username, "password", password));
    }

    long newWorkspace(Person owner) {
        return post(owner, "/api/workspace", Map.of("name", "Workspace", "description", "Text")).id();
    }

    long newProject(Person owner, long workspaceId) {
        return post(owner, "/api/projects", Map.of("projectName", "Project", "description", "Text", "workspaceId", workspaceId)).id();
    }

    Answer createIssue(Person person, long projectId, String title, String status, String priority) {
        return post(person, "/api/issues", Map.of("title", title, "description", "Text",
                "status", status, "priority", priority, "projectId", projectId));
    }

    long newIssue(Person person, long projectId) {
        return createIssue(person, projectId, "Issue", "TO_DO", "LOW").id();
    }

    void addMember(Person owner, long workspaceId, Person member) {
        assertEquals(200, post(owner, "/api/workspace/" + workspaceId + "/members", Map.of("username", member.username())).status());
    }

    int count(String table, String where, Object... args) {
        return db.queryForObject("select count(*) from " + table + " where " + where, Integer.class, args);
    }
}
