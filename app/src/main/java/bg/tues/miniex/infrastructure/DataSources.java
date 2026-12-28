package bg.tues.miniex.infrastructure;

import com.zaxxer.hikari.HikariDataSource;
import java.util.Map;

/** Свързва се с базата, описана в променливите на средата. Без тях ползва локалната от deploy/docker-compose.yml. */
public final class DataSources {

    private DataSources() {
    }

    public static HikariDataSource from(Map<String, String> environment) {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(environment.getOrDefault("DB_URL", "jdbc:postgresql://127.0.0.1:5433/miniex"));
        dataSource.setUsername(environment.getOrDefault("DB_USER", "postgres"));
        dataSource.setPassword(environment.getOrDefault("DB_PASSWORD", "postgres"));
        dataSource.setSchema("miniex");
        return dataSource;
    }
}
