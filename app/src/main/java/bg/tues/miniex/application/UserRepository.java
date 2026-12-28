package bg.tues.miniex.application;

import java.util.Optional;

public interface UserRepository {

    /** Връща празно, ако имейлът вече е зает. */
    Optional<User> add(String email, String passwordHash, String displayName);

    Optional<StoredUser> findByEmail(String email);

    /** Потребителят заедно с хеша на паролата му. Не излиза извън входа. */
    record StoredUser(User user, String passwordHash) {
    }
}
