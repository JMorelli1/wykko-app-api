package com.wykko.wykko_app_api.support;

import com.wykko.wykko_app_api.TestcontainersConfiguration;
import com.wykko.wykko_app_api.model.dto.CreateAccountRequest;
import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.repository.UserRepository;
import com.wykko.wykko_app_api.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.docker.compose.enabled=false")
@Import({TestcontainersConfiguration.class, SessionHttpTestSupport.ClockConfiguration.class})
public abstract class SessionHttpTestSupport {
    protected static final String PASSWORD = "a valid test password";
    @LocalServerPort protected int port;
    @Autowired protected ObjectMapper json;
    @Autowired protected UserRepository users;
    @Autowired protected UserService userService;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected MutableClock clock;

    @BeforeEach
    void resetSessionsAndClock() {
        jdbc.update("DELETE FROM spring_session");
        clock.now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }

    protected User account(AccountRole role) {
        return userService.createAccount(new CreateAccountRequest("Real", "Account",
                UUID.randomUUID() + "@session.test", role, PASSWORD));
    }

    protected Browser browser() { return new Browser(new CookieManager(null, CookiePolicy.ACCEPT_ALL)); }

    protected final class Browser {
        public final CookieManager cookies;
        private final HttpClient client;
        public Browser(CookieManager cookies) {
            this.cookies = cookies;
            client = HttpClient.newBuilder().cookieHandler(cookies).build();
        }
        public HttpResponse<String> get(String path) throws Exception { return send("GET", path, null, null, null); }
        public HttpResponse<byte[]> getBytes(String path) throws Exception {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
            return client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        }
        public HttpResponse<String> send(String method, String path, String body, String contentType, String token) throws Exception {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
            if (contentType != null) request.header("Content-Type", contentType);
            if (token != null) request.header("X-CSRF-TOKEN", token);
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
        public String csrf() throws Exception {
            var result = get("/auth/csrf");
            assertThat(result.statusCode()).isEqualTo(200);
            assertThat(result.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
            assertThat(node(result).path("headerName").asString()).isEqualTo("X-CSRF-TOKEN");
            return node(result).path("token").asString();
        }
        public HttpResponse<String> login(String email, String password, String token) throws Exception {
            return send("POST", "/auth/login", "email=" + encode(email) + "&password=" + encode(password),
                    "application/x-www-form-urlencoded", token);
        }
        public String cookieHeader() {
            return cookies.getCookieStore().getCookies().stream().filter(c -> !c.hasExpired())
                    .map(c -> c.getName() + "=" + c.getValue()).findFirst().orElseThrow();
        }
    }

    protected JsonNode node(HttpResponse<String> result) { return json.readTree(result.body()); }
    protected static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }

    protected HttpResponse<String> replay(String cookie, String path) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Cookie", cookie).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class ClockConfiguration {
        @Bean @Primary MutableClock testClock() { return new MutableClock(); }
    }

    public static class MutableClock extends Clock {
        public volatile Instant now = Instant.now();
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return this; }
        public Instant instant() { return now; }
    }
}
