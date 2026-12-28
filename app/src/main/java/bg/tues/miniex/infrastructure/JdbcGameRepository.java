package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.CommandResult;
import bg.tues.miniex.application.GameId;
import bg.tues.miniex.application.GameRepository;
import bg.tues.miniex.application.GameState;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;

/** Пази игрите в PostgreSQL. */
public final class JdbcGameRepository implements GameRepository {

    private final DataSource dataSource;

    public JdbcGameRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public GameState load(GameId game) {
        try (Connection connection = dataSource.getConnection()) {
            GameRows rows = new GameRows(connection, game);
            return new GameState(new ExchangeReader(rows).read(), new EconomyReader(rows).read(),
                    new BotReader(rows).read(), new JdbcIdGenerator(dataSource));
        } catch (SQLException e) {
            throw new DatabaseException("cannot load game " + game.value(), e);
        }
    }

    /** Всичко или нищо: до {@code commit} никой не вижда промените, а при грешка те изчезват. */
    @Override
    public void save(GameId game, CommandResult result) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                new ResultWriter(connection, game).write(result);
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        } catch (SQLException e) {
            throw new DatabaseException("cannot save game " + game.value(), e);
        }
    }
}
