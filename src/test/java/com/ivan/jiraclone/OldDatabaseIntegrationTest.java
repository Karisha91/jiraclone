package com.ivan.jiraclone;

import com.fasterxml.jackson.databind.JsonNode;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.sql.DataSource;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Starts the app on a database like the live one: built by ddl-auto=update of older versions, with rows in it,
 * and without Flyway. See src/test/resources/old-database.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OldDatabaseIntegrationTest extends AppTest {

    private static final List<String> TABLES = List.of("users", "projects", "project_members", "issues", "comments",
            "notifications", "workspace", "workspace_members", "password_reset_tokens", "audit_logs");

    private static EmbeddedPostgres postgres;
    private static Map<String, Integer> rowsBefore;

    @DynamicPropertySource
    static void oldDatabase(DynamicPropertyRegistry registry) throws IOException {
        if (postgres == null) {
            postgres = EmbeddedPostgres.start();
            JdbcTemplate old = fill(postgres.getPostgresDatabase(), "1-july.sql", "2-august.sql");
            old.update("update users set password = ?", new BCryptPasswordEncoder().encode("secret"));
            rowsBefore = countRows(old, TABLES);
        }
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        // The settings that decide what happens to the live database come from the real file, not from the one for tests
        Properties live = PropertiesLoaderUtils.loadProperties(new FileSystemResource("src/main/resources/application.properties"));
        for (String name : List.of("spring.flyway.baseline-on-migrate", "spring.flyway.baseline-version", "spring.jpa.hibernate.ddl-auto")) {
            registry.add(name, () -> live.getProperty(name));
        }
    }

    private static JdbcTemplate fill(DataSource database, String... files) {
        for (String file : files) {
            new ResourceDatabasePopulator(new ClassPathResource("old-database/" + file)).execute(database);
        }
        return new JdbcTemplate(database);
    }

    private static Map<String, Integer> countRows(JdbcTemplate database, List<String> tables) {
        Map<String, Integer> rows = new TreeMap<>();
        tables.forEach(table -> rows.put(table, database.queryForObject("select count(*) from " + table, Integer.class)));
        return rows;
    }

    private Person old(String username) {
        String token = login(username, "secret").json().get("token").asText();
        return new Person(callWithToken(token, HttpMethod.GET, "/api/users/me", null).id(), username, token);
    }

    private String workspaceOf(String project) {
        return db.queryForObject("select u.username || ': ' || w.name from projects p join workspace w on w.id = p.workspace_id "
                + "join users u on u.id = w.owner_id where p.name = ?", String.class, project);
    }

    private List<String> column(String project, String status) {
        return db.queryForList("select i.title || ' ' || i.position::int from issues i join projects p on p.id = i.project_id "
                + "where p.name = ? and i.status = ? order by i.position", String.class, project, status);
    }

    @Test
    @Order(1)
    void noRowIsLost() {
        Map<String, Integer> expected = new TreeMap<>(rowsBefore);
        expected.merge("workspace", 3, Integer::sum); // for Ana, Petra and the admin
        expected.merge("workspace_members", 1, Integer::sum); // Marko worked in Ana's project
        assertEquals(expected, countRows(db, TABLES));
        assertEquals("With seeds", db.queryForObject("select content from comments", String.class));
        assertEquals(2, count("projects", "owner_id = 1"), "The old owner is still saved");
        assertEquals("BASELINE", db.queryForObject("select type from flyway_schema_history where version = '1'", String.class));
    }

    @Test
    @Order(2)
    void projectsWithoutAWorkspaceGetOne() {
        assertEquals("ana: Earlier projects", workspaceOf("Bakery"));
        assertEquals("ana: Earlier projects", workspaceOf("Garden"));
        assertEquals("petra: Earlier projects", workspaceOf("Attic"));
        assertEquals("admin: Earlier projects", workspaceOf("Empty"));
        assertEquals("marko: Marko's shop", workspaceOf("Shop"));
    }

    @Test
    @Order(3)
    void everyCardHasItsOwnPositionAndTheOrderStays() {
        assertEquals(List.of("Bread 1000", "Rolls 2000", "Cake 3000"), column("Bakery", "TO_DO"));
        assertEquals(List.of("Same first 1000", "Same second 2000", "Same third 3000"), column("Shop", "IN_REVIEW"));
        assertEquals(List.of("Has one 1000", "No position 2000"), column("Shop", "DONE"));
        assertEquals(List.of("Good first 1500", "Good second 2500"), column("Shop", "TO_DO"), "Good positions are not touched");
    }

    @Test
    @Order(4)
    void anOldIssueCanBeMoved() {
        Person ana = old("ana"), marko = old("marko");
        long bread = db.queryForObject("select id from issues where title = 'Bread'", Long.class);
        for (Person person : List.of(ana, marko)) {
            Answer moved = call(person, HttpMethod.PATCH, "/api/issues/" + bread + "/move", Map.of("status", "DONE", "position", 1500));
            assertEquals(200, moved.status(), moved.text());
        }
        JsonNode issue = get(ana, "/api/issues/" + bread).json();
        assertEquals("DONE", issue.get("status").asText());
        assertEquals(1500, issue.get("position").asDouble());
        assertEquals(2, count("audit_logs", "action = 'ISSUE_MOVED' and entity_id = ?", bread));
        assertEquals(404, get(old("petra"), "/api/issues/" + bread).status());
    }

    @Test
    @Order(5)
    void theOwnerOfAnOldProjectCanDeleteTheirAccount() {
        Person ana = old("ana");
        for (JsonNode workspace : get(ana, "/api/workspace").json()) {
            if (workspace.get("owner").get("id").asLong() == ana.id()) {
                // Marko takes over, so that the project and its old owner stay in the database
                db.update("update workspace set owner_id = 2 where id = ?", workspace.get("id").asLong());
            }
        }
        db.update("delete from workspace_members where user_id = 2");
        Answer deleted = delete(ana, "/api/users/me");
        assertEquals(200, deleted.status(), deleted.text());
        assertEquals(1, count("projects", "name = 'Bakery' and owner_id is null"));
    }

    /** Every age of the old database must end with the same columns and checks as a new one. */
    @Test
    @Order(6)
    void oldAndNewDatabasesEndTheSame() {
        List<String> expected = structureAfterMigration("new_one");
        assertEquals(expected, structureAfterMigration("from_july", "1-july.sql"));
        assertEquals(expected, structureAfterMigration("from_august", "1-july.sql", "2-august.sql"));
    }

    private static List<String> structureAfterMigration(String name, String... oldFiles) {
        new JdbcTemplate(postgres.getPostgresDatabase()).execute("create database " + name);
        DataSource database = postgres.getDatabase("postgres", name);
        JdbcTemplate jdbc = fill(database, oldFiles);
        Flyway.configure().dataSource(database).baselineOnMigrate(true).baselineVersion("1").load().migrate();
        List<String> structure = jdbc.queryForList("""
                select table_name || '.' || column_name || ' ' || data_type || ' ' || coalesce(character_maximum_length, 0) || ' ' || is_nullable
                from information_schema.columns
                where table_schema = 'public' and table_name <> 'flyway_schema_history'
                  and (table_name, column_name) <> ('projects', 'owner_id')
                order by 1""", String.class);
        // Names of keys differ, so only what they say. The old key of projects.owner_id is extra.
        structure.addAll(jdbc.queryForList("""
                select conrelid::regclass || ' ' || pg_get_constraintdef(oid) from pg_constraint
                where contype in ('c', 'f', 'u') and conrelid <> 0 and conrelid::regclass::text <> 'flyway_schema_history'
                  and connamespace = 'public'::regnamespace and pg_get_constraintdef(oid) not like 'FOREIGN KEY (owner_id)%SET NULL'
                order by 1""", String.class));
        return structure;
    }
}
