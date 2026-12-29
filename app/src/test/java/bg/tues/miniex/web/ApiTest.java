package bg.tues.miniex.web;

import static org.assertj.core.api.Assertions.assertThat;

import bg.tues.miniex.infrastructure.DatabaseTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Истински сървър с истинска база. Всеки клиент е отделен браузър със собствена бисквитка. */
class ApiTest extends DatabaseTest {

    private Server server;
    private final Browser teacher = new Browser();
    private final Browser ana = new Browser();
    private String game;
    private long nova;

    @BeforeEach
    void startServerWithOneGame() throws Exception {
        server = new Server(dataSource, 0, Duration.ofMillis(100), false);
        teacher.register("teacher");
        ana.register("ana");
        JsonNode created = teacher.post("/api/games", "{'name':'11А','startingCash':10000,'seed':42}", 201);
        game = "/api/games/" + created.get("id").asLong();
        ana.post("/api/games/join", "{'code':'" + created.get("joinCode").asText() + "'}", 200);
        for (JsonNode company : ana.get(game + "/companies", 200)) {
            if (company.get("ticker").asText().equals("NOVA")) {
                nova = company.get("id").asLong();
            }
        }
    }

    @AfterEach
    void stopServer() {
        server.close();
    }

    @Test
    void playerBuysFromTheBotsAndSeesItInThePortfolio() throws Exception {
        waitForOffers();

        JsonNode order = ana.post(game + "/orders", "{'companyId':" + nova + ",'side':'BUY','quantity':10}", 201);

        assertThat(order.get("status").asText()).isEqualTo("FILLED");
        JsonNode portfolio = ana.get(game + "/portfolio", 200);
        assertThat(portfolio.get("positions").get(0).get("ticker").asText()).isEqualTo("NOVA");
        assertThat(portfolio.get("positions").get(0).get("quantity").asLong()).isEqualTo(10);
        assertThat(portfolio.get("cash").decimalValue()).isBetween(dec("9400"), dec("9600"));
        JsonNode leaderboard = ana.get(game + "/leaderboard", 200);
        assertThat(leaderboard).hasSize(1);
        assertThat(leaderboard.get(0).get("name").asText()).isEqualTo("ana");
        assertThat(ana.get(game + "/companies/" + nova + "/candles?minutes=5", 200)).isNotEmpty();
    }

    @Test
    void waitingOrderCanBeSeenAndCancelled() throws Exception {
        long id = ana.post(game + "/orders",
                "{'companyId':" + nova + ",'side':'BUY','quantity':10,'limitPrice':40.50}", 201).get("id").asLong();

        assertThat(ana.get(game + "/orders?status=open", 200)).hasSize(1);
        // 405.00 и 0.40 комисиона.
        assertThat(ana.get(game + "/portfolio", 200).get("reservedCash").decimalValue())
                .isEqualByComparingTo("405.40");
        assertThat(ana.delete(game + "/orders/" + id, 200).get("status").asText()).isEqualTo("CANCELLED");
        assertThat(ana.get(game + "/orders?status=open", 200)).isEmpty();
        assertThat(ana.get(game + "/orders", 200)).hasSize(1);
        assertThat(ana.delete(game + "/orders/" + id, 404).get("error").asText()).isEqualTo("UNKNOWN_ORDER");
    }

    @Test
    void adminAnnouncesAnEventAndTheNextReportFeelsIt() throws Exception {
        JsonNode event = teacher.post(game + "/events",
                "{'title':'Скандал','target':'COMPANY','targetId':" + nova + ",'effect':-0.9,'duration':1}", 201);
        assertThat(event.get("title").asText()).isEqualTo("Скандал");

        JsonNode quarter = teacher.post(game + "/quarters/next", "", 200);

        assertThat(quarter.get("quarter").asInt()).isEqualTo(1);
        JsonNode reports = ana.get(game + "/companies/" + nova, 200).get("reports");
        assertThat(reports).hasSize(5);
        assertThat(reports.get(0).get("surprise").decimalValue()).isNegative();
        assertThat(ana.post(game + "/quarters/next", "", 403).get("error").asText()).isEqualTo("NOT_THE_ADMIN");
    }

    @Test
    void finishedGameStillShowsItsResultButTakesNoOrders() throws Exception {
        waitForOffers();
        ana.post(game + "/finish", "", 403);

        assertThat(teacher.post(game + "/finish", "", 200).get(0).get("name").asText()).isEqualTo("ana");

        assertThat(ana.post(game + "/orders", "{'companyId':" + nova + ",'side':'BUY','quantity':1}", 409)
                .get("error").asText()).isEqualTo("GAME_FINISHED");
        assertThat(ana.get(game + "/leaderboard", 200)).hasSize(1);
        assertThat(ana.get(game + "/companies/" + nova + "/book", 200).get("asks")).isEmpty();
        // Ботовете продължават да опитват на всеки 100 ms, но вече нищо не се променя.
        Thread.sleep(300);
        assertThat(ana.get(game + "/companies/" + nova + "/book", 200).get("asks")).isEmpty();
    }

    @Test
    void nothingIsVisibleWithoutLoginOrMembership() throws Exception {
        Browser stranger = new Browser();
        for (String path : new String[] {"/api/games", game + "/companies", game + "/portfolio",
                game + "/leaderboard", game + "/companies/" + nova + "/book"}) {
            stranger.get(path, 401);
        }
        stranger.register("stranger");
        stranger.get(game + "/companies", 403);
        stranger.get(game + "/portfolio", 403);
        stranger.post(game + "/orders", "{'companyId':" + nova + ",'side':'BUY','quantity':1}", 403);

        ana.post("/api/auth/logout", "", 204);
        ana.get("/api/games", 401);
    }

    @Test
    void siteOpensWithoutLogin() throws Exception {
        Browser stranger = new Browser();

        HttpResponse<String> page = stranger.send("GET", "/", "", 200);

        assertThat(page.body()).contains("<title>MiniEx</title>").contains("Моите игри");
        assertThat(page.headers().firstValue("Content-Security-Policy")).isPresent();
        assertThat(stranger.send("GET", "/app.js", "", 200).body()).contains("showGames");
    }

    @Test
    void sessionCookieIsHiddenFromScriptsAndOtherSites() throws Exception {
        String cookie = ana.send("POST", "/api/auth/login", "{'email':'ana@test.bg','password':'correct horse'}", 200)
                .headers().firstValue("Set-Cookie").orElseThrow();

        assertThat(cookie).contains("HttpOnly").contains("SameSite=Strict");
    }

    @Test
    void badInputIsTheClientsMistake() throws Exception {
        String order = "{'companyId':" + nova + ",'side':'BUY',";
        for (String body : new String[] {"", "null", "{", order + "'quantity':0}", order + "'quantity':1.5}",
                order + "'quantity':'1'}", order + "'limitPrice':48}", order + "'quantity':1,'limitPrice':48.505}",
                order + "'quantity':1,'limitPrice':1e999999999}", order + "'quantity':1,'limitPrice':-1}"}) {
            assertThat(ana.post(game + "/orders", body, 400).get("error").asText()).isEqualTo("INVALID_INPUT");
        }
        ana.get("/api/games/abc/companies", 400);
        ana.post("/api/games/join", "{'code':'NOSUCH'}", 404);
        ana.get(game + "/companies/999999", 404);
        ana.post(game + "/orders", order + "'quantity':1,'limitPrice':1}", 422);
        ana.post(game + "/orders", order + "'quantity':1000,'limitPrice':48}", 422);
        teacher.post(game + "/events", "{'title':'x','target':'MARKET','effect':2,'duration':1}", 400);
        // След всички откази играта работи.
        assertThat(ana.get(game + "/portfolio", 200).get("netWorth").decimalValue()).isEqualByComparingTo("10000");
    }

    private void waitForOffers() throws Exception {
        for (int i = 0; i < 100; i++) {
            if (!ana.get(game + "/companies/" + nova + "/book", 200).get("asks").isEmpty()) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("the bots never offered anything");
    }

    private static BigDecimal dec(String value) {
        return new BigDecimal(value);
    }

    private final class Browser {

        private final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        private final ObjectMapper json = new ObjectMapper();

        void register(String name) throws Exception {
            post("/api/auth/register", "{'email':'" + name + "@test.bg','password':'correct horse','displayName':'"
                    + name + "'}", 201);
        }

        JsonNode get(String path, int expectedStatus) throws Exception {
            return json.readTree(send("GET", path, "", expectedStatus).body());
        }

        JsonNode post(String path, String body, int expectedStatus) throws Exception {
            return json.readTree(send("POST", path, body, expectedStatus).body());
        }

        JsonNode delete(String path, int expectedStatus) throws Exception {
            return json.readTree(send("DELETE", path, "", expectedStatus).body());
        }

        /** За четимост тестовете пишат JSON с единични кавички. */
        HttpResponse<String> send(String method, String path, String body, int expectedStatus) throws Exception {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + server.port() + path))
                    .method(method, BodyPublishers.ofString(body.replace('\'', '"'))).build();
            HttpResponse<String> response = client.send(request, BodyHandlers.ofString());
            assertThat(response.statusCode()).as(method + " " + path + " " + body + " -> " + response.body())
                    .isEqualTo(expectedStatus);
            return response;
        }
    }
}
