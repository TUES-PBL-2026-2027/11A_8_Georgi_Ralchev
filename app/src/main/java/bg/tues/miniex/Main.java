package bg.tues.miniex;

import bg.tues.miniex.infrastructure.DataSources;
import bg.tues.miniex.web.Server;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Duration;
import java.util.Map;

/** Пуска сървъра с настройките от променливите на средата. */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        Map<String, String> environment = System.getenv();
        HikariDataSource dataSource = DataSources.from(environment);
        Server server = new Server(dataSource,
                Integer.parseInt(environment.getOrDefault("PORT", "8080")),
                Duration.ofSeconds(Long.parseLong(environment.getOrDefault("BOT_PAUSE_SECONDS", "3"))),
                Boolean.parseBoolean(environment.getOrDefault("SECURE_COOKIE", "false")));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.close();
            dataSource.close();
        }));
    }
}
