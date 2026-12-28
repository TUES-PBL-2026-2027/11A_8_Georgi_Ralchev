package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.IdGenerator;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.ParticipantId;
import javax.sql.DataSource;

/** Взима номерата от броячите на таблиците, затова са различни и между отделните игри. */
final class JdbcIdGenerator implements IdGenerator {

    private static final String NEXT_ID = "SELECT nextval(pg_get_serial_sequence(?, 'id'))";

    private final Database database;

    JdbcIdGenerator(DataSource dataSource) {
        this.database = new Database(dataSource);
    }

    @Override
    public OrderId nextOrder() {
        return new OrderId(next("orders"));
    }

    @Override
    public ParticipantId nextParticipant() {
        return new ParticipantId(next("participants"));
    }

    private long next(String table) {
        return database.run(sql -> sql.insert(NEXT_ID, table));
    }
}
