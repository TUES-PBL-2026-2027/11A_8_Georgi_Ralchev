package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.GameId;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/** Заявки, чийто единствен параметър е номерът на играта. */
final class GameRows {

    private final Connection connection;
    private final GameId game;

    GameRows(Connection connection, GameId game) {
        this.connection = connection;
        this.game = game;
    }

    <T> List<T> list(String sql, RowMapper<T> mapper) throws SQLException {
        return new Sql(connection).list(sql, mapper, game.value());
    }

    /** Редът от таблицата games. */
    <T> T game(String sql, RowMapper<T> mapper) throws SQLException {
        List<T> rows = list(sql, mapper);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("no game " + game.value());
        }
        return rows.getFirst();
    }
}
