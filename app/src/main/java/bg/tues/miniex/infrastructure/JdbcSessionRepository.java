package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.SessionRepository;
import bg.tues.miniex.application.User;
import bg.tues.miniex.application.UserId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import javax.sql.DataSource;

public final class JdbcSessionRepository implements SessionRepository {

    private static final String ADD = """
            INSERT INTO sessions (token_hash, user_id, created_at, expires_at) VALUES (?, ?, ?, ?)
            """;

    private static final String FIND_USER = """
            SELECT u.id, u.email, u.display_name
            FROM sessions s
            JOIN users u ON u.id = s.user_id
            WHERE s.token_hash = ? AND s.expires_at > ?
            """;

    private final Database database;

    public JdbcSessionRepository(DataSource dataSource) {
        this.database = new Database(dataSource);
    }

    @Override
    public void add(String tokenHash, UserId user, Instant now, Instant expiresAt) {
        database.transaction(sql -> {
            sql.update("DELETE FROM sessions WHERE user_id = ? AND expires_at <= ?", user.value(), time(now));
            return sql.update(ADD, tokenHash, user.value(), time(now), time(expiresAt));
        });
    }

    @Override
    public Optional<User> findUser(String tokenHash, Instant now) {
        return database.run(sql -> sql.first(FIND_USER, JdbcUserRepository::user, tokenHash, time(now)));
    }

    @Override
    public void remove(String tokenHash) {
        database.run(sql -> sql.update("DELETE FROM sessions WHERE token_hash = ?", tokenHash));
    }

    private static OffsetDateTime time(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
