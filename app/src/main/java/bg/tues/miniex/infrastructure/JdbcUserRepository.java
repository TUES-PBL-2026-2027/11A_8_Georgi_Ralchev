package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.User;
import bg.tues.miniex.application.UserId;
import bg.tues.miniex.application.UserRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import javax.sql.DataSource;

public final class JdbcUserRepository implements UserRepository {

    // Базата решава дали имейлът е зает. Проверка преди записа не би хванала две заявки в един и същи миг.
    private static final String ADD = """
            INSERT INTO users (email, password_hash, display_name) VALUES (?, ?, ?)
            ON CONFLICT (lower(email)) DO NOTHING
            RETURNING id, email, display_name
            """;

    private static final String FIND = """
            SELECT id, email, display_name, password_hash FROM users WHERE lower(email) = lower(?)
            """;

    private final Database database;

    public JdbcUserRepository(DataSource dataSource) {
        this.database = new Database(dataSource);
    }

    @Override
    public Optional<User> add(String email, String passwordHash, String displayName) {
        return database.run(sql -> sql.first(ADD, JdbcUserRepository::user, email, passwordHash, displayName));
    }

    @Override
    public Optional<StoredUser> findByEmail(String email) {
        return database.run(sql -> sql.first(FIND,
                row -> new StoredUser(user(row), row.getString("password_hash")), email));
    }

    static User user(ResultSet row) throws SQLException {
        return new User(new UserId(row.getLong("id")), row.getString("email"), row.getString("display_name"));
    }
}
