package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.GameId;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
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
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, game.value());
            try (ResultSet row = statement.executeQuery()) {
                List<T> result = new ArrayList<>();
                while (row.next()) {
                    result.add(mapper.map(row));
                }
                return result;
            }
        }
    }

    /** Редът от таблицата games. */
    <T> T game(String sql, RowMapper<T> mapper) throws SQLException {
        List<T> rows = list(sql, mapper);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("no game " + game.value());
        }
        return rows.getFirst();
    }

    @FunctionalInterface
    interface RowMapper<T> {

        T map(ResultSet row) throws SQLException;
    }
}
