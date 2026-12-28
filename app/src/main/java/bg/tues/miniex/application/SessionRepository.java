package bg.tues.miniex.application;

import java.time.Instant;
import java.util.Optional;

/** Кой е влязъл. Пази се само хешът на токена, затова откраднато копие на базата не дава вход. */
public interface SessionRepository {

    void add(String tokenHash, UserId user, Instant now, Instant expiresAt);

    Optional<User> findUser(String tokenHash, Instant now);

    void remove(String tokenHash);
}
