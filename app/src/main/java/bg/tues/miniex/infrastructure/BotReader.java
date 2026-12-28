package bg.tues.miniex.infrastructure;

import bg.tues.miniex.bot.Bot;
import bg.tues.miniex.bot.BotType;
import bg.tues.miniex.engine.ParticipantId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.SplittableRandom;

/** Чете кои участници в играта са ботове и дава на всеки неговата стратегия. */
final class BotReader {

    // Ботовете играят по реда на влизането си.
    private static final String BOTS = """
            SELECT p.id, p.bot_type, g.random_seed
            FROM participants p
            JOIN games g ON g.id = p.game_id
            WHERE p.game_id = ? AND p.bot_type IS NOT NULL
            ORDER BY p.id
            """;

    private final GameRows rows;

    BotReader(GameRows rows) {
        this.rows = rows;
    }

    List<Bot> read() throws SQLException {
        return rows.list(BOTS, BotReader::bot);
    }

    private static Bot bot(ResultSet row) throws SQLException {
        long id = row.getLong("id");
        SplittableRandom random = new SplittableRandom(row.getLong("random_seed") + id);
        return new Bot(new ParticipantId(id), BotType.valueOf(row.getString("bot_type")).strategy(random));
    }
}
