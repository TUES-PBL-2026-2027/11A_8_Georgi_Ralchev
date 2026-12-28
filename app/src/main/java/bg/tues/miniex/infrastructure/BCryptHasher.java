package bg.tues.miniex.infrastructure;

import at.favre.lib.crypto.bcrypt.BCrypt;
import bg.tues.miniex.application.PasswordHasher;

/** BCrypt е бавен нарочно: който открадне базата, не може да пробва милиони пароли в секунда. */
public final class BCryptHasher implements PasswordHasher {

    // 2^10 повторения, около десета от секундата на парола.
    private static final int COST = 10;

    @Override
    public String hash(String password) {
        return BCrypt.withDefaults().hashToString(COST, password.toCharArray());
    }

    @Override
    public boolean matches(String password, String hash) {
        return BCrypt.verifyer().verify(password.toCharArray(), hash).verified;
    }
}
