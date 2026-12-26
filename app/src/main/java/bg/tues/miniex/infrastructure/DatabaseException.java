package bg.tues.miniex.infrastructure;

import java.sql.SQLException;

/** Базата не можа да изпълни заявка. */
public final class DatabaseException extends RuntimeException {

    public DatabaseException(String message, SQLException cause) {
        super(message, cause);
    }
}
