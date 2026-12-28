package bg.tues.miniex.application;

import bg.tues.miniex.engine.Money;

/** @param seed от него зависят всички случайни числа в икономиката */
public record NewGame(String name, UserId admin, Money startingCash, long seed) {

    public NewGame {
        name = name.strip();
        if (name.isEmpty() || name.length() > 60) {
            throw new IllegalArgumentException("game name must have 1 to 60 characters");
        }
        if (startingCash.compareTo(Money.of("100.00")) < 0 || startingCash.compareTo(Money.of("1000000.00")) > 0) {
            throw new IllegalArgumentException("starting cash must be between 100 and 1000000");
        }
    }
}
