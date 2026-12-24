package com.healthos.healthos.config;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hosts often provide {@code DATABASE_URL} as {@code postgres://user:pass@host:port/db}
 * or as {@code jdbc:postgresql://...}. Spring needs a JDBC URL and the Postgres driver.
 * If the variable is missing, leave the default H2 datasource in place.
 */
public class ProdDataSourceEnvironmentPostProcessor implements EnvironmentPostProcessor {

    /** user:password@host:port, where only the host is required. */
    private static final Pattern AUTHORITY = Pattern.compile("(?:(.*)@)?([\\w.-]+|\\[[0-9a-fA-F:.]+])(?::(\\d+))?");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (List.of(environment.getActiveProfiles()).contains("test")) {
            return; // tests must never touch a real database
        }
        String databaseUrl = firstRealUrl(
                environment.getProperty("DATABASE_URL"),
                environment.getProperty("SPRING_DATASOURCE_URL")
        );
        if (databaseUrl == null) {
            return;
        }

        Map<String, Object> mapped = new HashMap<>();
        mapped.put("spring.datasource.driver-class-name", "org.postgresql.Driver");
        mapped.put("spring.jpa.database-platform", "org.hibernate.dialect.PostgreSQLDialect");

        if (databaseUrl.startsWith("jdbc:")) {
            mapped.put("spring.datasource.url", databaseUrl);
        } else {
            try {
                URI uri = URI.create(databaseUrl);
                // java.net.URI has no host for names with an underscore, which Docker Compose services often have
                Matcher authority = AUTHORITY.matcher(uri.getRawAuthority() == null ? "" : uri.getRawAuthority());
                if (!authority.matches()) {
                    throw new IllegalArgumentException("no host");
                }
                String userInfo = authority.group(1) == null ? null
                        : URLDecoder.decode(authority.group(1).replace("+", "%2B"), StandardCharsets.UTF_8);
                if (userInfo != null && userInfo.contains(":")) {
                    int split = userInfo.indexOf(':');
                    mapped.put("spring.datasource.username", userInfo.substring(0, split));
                    mapped.put("spring.datasource.password", userInfo.substring(split + 1));
                } else if (userInfo != null) {
                    mapped.put("spring.datasource.username", userInfo);
                }
                String path = uri.getPath() == null ? "" : uri.getPath();
                if (path.startsWith("/")) {
                    path = path.substring(1);
                }
                String port = authority.group(3) == null ? "5432" : authority.group(3);
                String jdbc = "jdbc:postgresql://" + authority.group(2) + ":" + port + "/" + path;
                if (uri.getQuery() != null && !uri.getQuery().isBlank()) {
                    jdbc += "?" + uri.getQuery();
                }
                mapped.put("spring.datasource.url", jdbc);
            } catch (IllegalArgumentException ex) {
                // Falling back to H2 would silently lose data. The URL holds a password, so don't print it.
                throw new IllegalStateException("DATABASE_URL is not a valid postgres:// URL. "
                        + "Check the host name, and percent-encode special characters in the password.");
            }
        }
        environment.getPropertySources().addFirst(new MapPropertySource("mappedDatabaseUrl", mapped));
    }

    private static String firstRealUrl(String... candidates) {
        for (int i = 0; i < candidates.length; i++) {
            if (candidates[i] == null || candidates[i].isBlank()) {
                continue;
            }
            // hosting dashboards keep the quotes and spaces that were pasted along
            String value = candidates[i].trim().replaceFirst("^([\"'])(.*)\\1$", "$2").trim();
            if (value.contains("${") || value.equals("null")) {
                continue;
            }
            if (value.startsWith("postgres://") || value.startsWith("postgresql://") || value.startsWith("jdbc:postgresql:")) {
                return value;
            }
            if (i == 0) {
                // Starting on the local H2 file would look healthy and lose every record at the next deploy.
                throw new IllegalStateException("DATABASE_URL is set but does not start with postgres://, postgresql:// or jdbc:postgresql:. "
                        + "Correct it, or remove it to use the local database.");
            }
        }
        return null;
    }
}
