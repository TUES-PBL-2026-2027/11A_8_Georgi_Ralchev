package bg.tues.miniex.application;

import bg.tues.miniex.engine.Money;

/** @param joinCode кодът, с който се влиза в играта */
public record GameInfo(GameId id, String name, String joinCode, UserId admin, GameStatus status, Money startingCash,
                       int quarter) {
}
