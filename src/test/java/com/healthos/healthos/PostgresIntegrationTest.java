package com.healthos.healthos;

import com.healthos.healthos.config.ProdDataSourceEnvironmentPostProcessor;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.env.MockEnvironment;

import java.net.HttpURLConnection;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Starts the app the way the host does, with only DATABASE_URL set, against a real Postgres. */
class PostgresIntegrationTest {

    private static final String DEVICE = "a".repeat(64);
    private static final String SECOND_DEVICE = "b".repeat(64);
    private final HttpClient http = HttpClient.newHttpClient();
    private String base;

    static {
        System.setProperty("sun.net.http.allowRestrictedHeaders", "true"); // lets the test send Origin
    }

    @Test
    void databaseUrlIsUsedAndOldDataSurvivesTheUpgrade() throws Exception {
        try (EmbeddedPostgres postgres = EmbeddedPostgres.start()) {
            Flyway.configure().dataSource(postgres.getPostgresDatabase()).target("1").load().migrate();
            try (Connection db = postgres.getPostgresDatabase().getConnection(); Statement sql = db.createStatement()) {
                sql.execute("INSERT INTO medicines (user_id, name, source, last_taken_at, created_at) "
                        + "VALUES (1, 'Old medicine', 'LOCAL_FALLBACK', now(), now())");
                sql.execute("INSERT INTO water_checks (user_id, verdict, source, created_at) VALUES (1, 'safe', 'GEMINI', now()), (1, 'caution', 'GEMINI', now())");
            }

            String url = "postgres://postgres:postgres@localhost:" + postgres.getPort() + "/postgres";
            try (ConfigurableApplicationContext app = new SpringApplicationBuilder(HealthosApplication.class).run(
                    "--DATABASE_URL=" + url, "--server.port=0", "--GEMINI_API_KEY=", "--EXA_API_KEY=",
                    "--healthos.seed-demo=false")) {
                base = "http://localhost:" + app.getEnvironment().getProperty("local.server.port");

                assertThat(send("GET", "/api/medicine", null, null)).contains("Old medicine");
                assertThat(send("GET", "/api/medicine", DEVICE, null)).as("the first device takes over old records").contains("Old medicine");
                assertThat(send("GET", "/api/water", DEVICE, null)).as("a photo is never safe, but a warning stays").contains("inconclusive").contains("caution").doesNotContain("\"safe\"");
                assertThat(send("GET", "/api/medicine", null, null)).isEqualTo("[]");
                assertThat(send("POST", "/api/me/sample-data", SECOND_DEVICE, "")).isNotNull();
                assertThat(send("GET", "/api/dashboard", SECOND_DEVICE, null)).contains("\"hasData\":true");
                assertThat(send("GET", "/api/blood", SECOND_DEVICE, null)).contains("flaggedValues");
                assertThat(send("POST", "/api/water/check", SECOND_DEVICE, "{\"ph\":7.2}")).contains("verdict");
                assertThat(send("GET", "/api/blood", SECOND_DEVICE, null)).as("sample data left with the first real record").isEqualTo("[]");
                assertThat(send("POST", "/api/chat", SECOND_DEVICE, "{\"message\":\"How is my glucose?\"}")).contains("ASSISTANT");
                // Postgres, unlike H2, refuses this character in text
                assertThat(send("POST", "/api/chat", SECOND_DEVICE, "{\"message\":\"a\\u0000b\"}")).contains("ASSISTANT");
                assertThat(sendForm("/api/medicine/scan", "name", "Ibu\0profen")).contains("Ibuprofen");
                assertThat(sendForm("/api/medicine/scan", "name", "Ibu\0profen")).contains("Ibuprofen");
                assertThat(sendForm("/api/blood/scan", "values", "{\"x\\u0000y\":5}")).contains("flaggedValues");
                send("DELETE", "/api/me", SECOND_DEVICE, null);
                assertThat(send("GET", "/api/dashboard", SECOND_DEVICE, null)).contains("\"hasData\":false");
            }

            try (Connection db = postgres.getPostgresDatabase().getConnection(); Statement sql = db.createStatement();
                 ResultSet doses = sql.executeQuery("SELECT count(*) FROM medicine_doses")) {
                doses.next();
                assertThat(doses.getInt(1)).as("the old dose was carried over, the deleted device's are gone").isEqualTo(1);
            }
        }
    }

    @Test
    void startsWithoutADefaultUser() throws Exception {
        String url = "jdbc:h2:mem:imported;MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url, "sa", "").load().migrate();
        try (Connection db = java.sql.DriverManager.getConnection(url, "sa", ""); Statement sql = db.createStatement()) {
            sql.execute("DELETE FROM users");
        }
        try (ConfigurableApplicationContext app = new SpringApplicationBuilder(HealthosApplication.class).profiles("test").run(
                "--spring.datasource.url=" + url, "--server.port=0", "--healthos.seed-demo=true")) {
            base = "http://localhost:" + app.getEnvironment().getProperty("local.server.port");
            assertThat(send("GET", "/api/blood", DEVICE, null)).isEqualTo("[]");
            send("DELETE", "/api/me", DEVICE, null);
        }
    }

    @Test
    void sharedServerRefusesRequestsWithoutADeviceKey() throws Exception {
        try (ConfigurableApplicationContext app = new SpringApplicationBuilder(HealthosApplication.class).profiles("test").run(
                "--spring.datasource.url=jdbc:h2:mem:locked;MODE=PostgreSQL", "--server.port=0", "--healthos.require-device-key=true")) {
            base = "http://localhost:" + app.getEnvironment().getProperty("local.server.port");
            assertThat(status("DELETE", "/api/me")).isEqualTo(401);
            assertThat(status("GET", "/api/blood")).isEqualTo(401);
            assertThat(status("GET", "/api/health")).isEqualTo(200);
            // what a browser sends before every call from the hosted web app
            HttpURLConnection preflight = (HttpURLConnection) URI.create(base + "/api/dashboard").toURL().openConnection();
            preflight.setRequestMethod("OPTIONS");
            preflight.setRequestProperty("Origin", "https://example.org");
            preflight.setRequestProperty("Access-Control-Request-Method", "GET");
            preflight.setRequestProperty("Access-Control-Request-Headers", "x-device-key");
            assertThat(preflight.getResponseCode()).isEqualTo(200);
            assertThat(preflight.getHeaderField("Access-Control-Allow-Headers")).containsIgnoringCase("x-device-key");
            assertThat(send("GET", "/api/blood", DEVICE, null)).isEqualTo("[]");

            // an oversized photo: the page on another origin must be able to read why it failed
            byte[] head = "--x\r\nContent-Disposition: form-data; name=\"image\"; filename=\"a.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".getBytes();
            byte[] tail = "\r\n--x--\r\n".getBytes();
            HttpResponse<String> tooLarge = http.send(HttpRequest.newBuilder(URI.create(base + "/api/medicine/scan"))
                    .header("Origin", "https://example.org").header("X-Device-Key", DEVICE)
                    .header("Content-Type", "multipart/form-data; boundary=x")
                    .POST(HttpRequest.BodyPublishers.ofByteArrays(java.util.List.of(head, new byte[12_000_000], tail))).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(tooLarge.statusCode()).isEqualTo(413);
            assertThat(tooLarge.body()).contains("over 8 MB");
            assertThat(tooLarge.headers().firstValue("Access-Control-Allow-Origin")).isPresent();
        }
    }

    private int status(String method, String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(base + path)).method(method, HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test
    void databaseUrlKeepsEveryPart() {
        MockEnvironment environment = new MockEnvironment().withProperty("DATABASE_URL", "postgres://us%40er:p%3Aa+ss@health_db:6543/app?sslmode=require");
        new ProdDataSourceEnvironmentPostProcessor().postProcessEnvironment(environment, new SpringApplication());
        assertThat(environment.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://health_db:6543/app?sslmode=require");
        assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("us@er");
        assertThat(environment.getProperty("spring.datasource.password")).isEqualTo("p:a+ss");
    }

    @Test
    void brokenDatabaseUrlStopsStartupWithoutPrintingThePassword() {
        MockEnvironment environment = new MockEnvironment().withProperty("DATABASE_URL", "postgres://user:se cret@host/db");
        assertThatThrownBy(() -> new ProdDataSourceEnvironmentPostProcessor()
                .postProcessEnvironment(environment, new SpringApplication()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DATABASE_URL")
                .hasMessageNotContaining("cret");
    }

    @Test
    void anUnknownKindOfDatabaseUrlNeverFallsBackToTheLocalFile() {
        for (String url : new String[]{"postgre://user:secret@host/db", "user:secret@host/db", "jdbc:mysql://host/db?password=secret"}) {
            assertThatThrownBy(() -> new ProdDataSourceEnvironmentPostProcessor()
                    .postProcessEnvironment(new MockEnvironment().withProperty("DATABASE_URL", url), new SpringApplication()))
                    .as(url).isInstanceOf(IllegalStateException.class).hasMessageNotContaining("secret");
        }
        MockEnvironment quoted = new MockEnvironment().withProperty("DATABASE_URL", " \"postgres://user:pass@host/db\" ");
        new ProdDataSourceEnvironmentPostProcessor().postProcessEnvironment(quoted, new SpringApplication());
        assertThat(quoted.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://host:5432/db");
        MockEnvironment none = new MockEnvironment();
        new ProdDataSourceEnvironmentPostProcessor().postProcessEnvironment(none, new SpringApplication());
        assertThat(none.getProperty("spring.datasource.url")).isNull();
    }

    private String sendForm(String path, String field, String value) throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create(base + path)).header("X-Device-Key", SECOND_DEVICE)
                .header("Content-Type", "multipart/form-data; boundary=x").POST(HttpRequest.BodyPublishers.ofString(
                        "--x\r\nContent-Disposition: form-data; name=\"" + field + "\"\r\n\r\n" + value + "\r\n--x--\r\n")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(path + ": " + response.body()).isEqualTo(200);
        return response.body();
    }

    private String send(String method, String path, String device, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path)).method(method,
                body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        if (device != null) {
            request.header("X-Device-Key", device);
        }
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(method + " " + path + ": " + response.body()).isBetween(200, 299);
        return response.body();
    }
}
