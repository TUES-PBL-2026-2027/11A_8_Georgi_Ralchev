package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.GameCatalog;
import bg.tues.miniex.application.GameId;
import bg.tues.miniex.application.GameInfo;
import bg.tues.miniex.application.GameStatus;
import bg.tues.miniex.application.NewGame;
import bg.tues.miniex.application.StartingMarket;
import bg.tues.miniex.application.UserId;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.ParticipantId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

public final class JdbcGameCatalog implements GameCatalog {

    private static final String GAMES =
            "SELECT id, name, join_code, admin_id, status, starting_cash, current_quarter FROM games ";

    private static final String OF_USER = GAMES + """
            WHERE admin_id = ? OR id IN (SELECT game_id FROM participants WHERE user_id = ?)
            ORDER BY id DESC
            """;

    private final Database database;

    public JdbcGameCatalog(DataSource dataSource) {
        this.database = new Database(dataSource);
    }

    @Override
    public GameInfo create(NewGame game, StartingMarket market) {
        GameId id = database.transaction(sql -> new GameCreator(sql).create(game, market));
        return find(id).orElseThrow();
    }

    @Override
    public Optional<GameInfo> find(GameId id) {
        return database.run(sql -> sql.first(GAMES + "WHERE id = ?", JdbcGameCatalog::game, id.value()));
    }

    @Override
    public Optional<GameInfo> findByCode(String joinCode) {
        return database.run(sql -> sql.first(GAMES + "WHERE join_code = ? AND status = 'RUNNING'",
                JdbcGameCatalog::game, joinCode));
    }

    @Override
    public List<GameInfo> ofUser(UserId user) {
        return database.run(sql -> sql.list(OF_USER, JdbcGameCatalog::game, user.value(), user.value()));
    }

    @Override
    public List<GameId> running() {
        return database.run(sql -> sql.list("SELECT id FROM games WHERE status = 'RUNNING' ORDER BY id",
                row -> new GameId(row.getLong("id"))));
    }

    @Override
    public Optional<ParticipantId> participant(GameId game, UserId user) {
        return database.run(sql -> sql.first("SELECT id FROM participants WHERE game_id = ? AND user_id = ?",
                row -> new ParticipantId(row.getLong("id")), game.value(), user.value()));
    }

    private static GameInfo game(ResultSet row) throws SQLException {
        return new GameInfo(new GameId(row.getLong("id")), row.getString("name"), row.getString("join_code"),
                new UserId(row.getLong("admin_id")), GameStatus.valueOf(row.getString("status")),
                new Money(row.getBigDecimal("starting_cash")), row.getInt("current_quarter"));
    }
}
