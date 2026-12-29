package bg.tues.miniex.web;

import bg.tues.miniex.application.AuthService;
import bg.tues.miniex.application.BotScheduler;
import bg.tues.miniex.application.GameLoops;
import bg.tues.miniex.application.GameService;
import bg.tues.miniex.infrastructure.BCryptHasher;
import bg.tues.miniex.infrastructure.JdbcGameCatalog;
import bg.tues.miniex.infrastructure.JdbcGameRepository;
import bg.tues.miniex.infrastructure.JdbcMarketQueries;
import bg.tues.miniex.infrastructure.JdbcSessionRepository;
import bg.tues.miniex.infrastructure.JdbcUserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.javalin.Javalin;
import io.javalin.json.JavalinJackson;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import javax.sql.DataSource;

/** Сглобява цялото приложение. Само тук се избира коя имплементация стои зад всеки интерфейс. */
public final class Server implements AutoCloseable {

    private static final long LARGEST_BODY = 10_000;

    private final GameLoops loops;
    private final BotScheduler bots;
    private final Javalin http;

    /** @param botPause колко време да чакат ботовете между два хода */
    public Server(DataSource dataSource, int port, Duration botPause, boolean secureCookie) {
        loops = new GameLoops(new JdbcGameRepository(dataSource), List.of());
        GameService games = new GameService(new JdbcGameCatalog(dataSource), loops);
        AuthService auth = new AuthService(new JdbcUserRepository(dataSource), new JdbcSessionRepository(dataSource),
                new BCryptHasher(), Clock.systemUTC());
        ObjectMapper json = Json.mapper();
        Api api = new Api(auth, games, new JdbcMarketQueries(dataSource), json, secureCookie);

        bots = new BotScheduler(loops::all);
        http = Javalin.create(config -> {
            config.startup.showJavalinBanner = false;
            config.http.maxRequestSize = LARGEST_BODY;
            config.jsonMapper(new JavalinJackson(json, false));
            config.staticFiles.add("/public");
            // Страницата изпълнява само собствените си файлове, дори някой да успее да вкара чужд код в нея.
            config.routes.before(ctx -> ctx.header("Content-Security-Policy",
                    "default-src 'self'; img-src 'self' data:; frame-ancestors 'none'"));
            api.addTo(config.routes);
            Errors.addTo(config.routes);
        });
        games.resumeRunningGames();
        http.start(port);
        bots.start(botPause);
    }

    public int port() {
        return http.port();
    }

    /** Първо спират новите заявки и ходовете на ботовете, а после опашките довършват наредените команди. */
    @Override
    public void close() {
        http.stop();
        bots.close();
        loops.close();
    }
}
