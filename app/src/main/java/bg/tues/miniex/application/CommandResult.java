package bg.tues.miniex.application;

import java.util.List;

/** Всичко, което една команда е променила и трябва да се запише заедно. */
public sealed interface CommandResult
        permits OrderResult, QuarterResult, BotRoundResult, EventResult, JoinResult,
                FinishResult {

    /** Какво да се съобщи на останалите, след като промяната е записана. */
    List<MarketEvent> events(GameId game);
}
