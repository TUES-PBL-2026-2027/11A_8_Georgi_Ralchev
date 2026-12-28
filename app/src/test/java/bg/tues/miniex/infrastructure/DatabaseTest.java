package bg.tues.miniex.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** Дава на всеки тест истински PostgreSQL с празна схема. */
@Testcontainers(disabledWithoutDocker = true)
public abstract class DatabaseTest {

    private static final Path SCRIPTS = Path.of("..", "database");

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16")
            .withCopyFileToContainer(MountableFile.forHostPath(SCRIPTS.resolve("schema.sql")), "/sql/schema.sql")
            .withCopyFileToContainer(MountableFile.forHostPath(SCRIPTS.resolve("seed.sql")), "/sql/seed.sql");

    protected HikariDataSource dataSource;

    @BeforeEach
    void openEmptyDatabase() throws Exception {
        runScript("schema.sql");
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        dataSource.setSchema("miniex");
        dataSource.setMaximumPoolSize(5);
    }

    @AfterEach
    void closeDatabase() {
        dataSource.close();
    }

    protected BigDecimal number(String sql) throws SQLException {
        return new BigDecimal(text(sql));
    }

    protected String text(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery(sql)) {
            row.next();
            return row.getString(1);
        }
    }

    protected void execute(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    protected static void runScript(String name) throws Exception {
        ExecResult result = POSTGRES.execInContainer("psql", "-q", "-v", "ON_ERROR_STOP=1",
                "-U", POSTGRES.getUsername(), "-d", POSTGRES.getDatabaseName(), "-f", "/sql/" + name);
        assertThat(result.getExitCode()).as(result.getStderr()).isZero();
    }
}
