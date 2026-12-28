package bg.tues.miniex.bot;

import bg.tues.miniex.engine.ParticipantId;

/** Участник, за когото вместо човек решава стратегия. */
public record Bot(ParticipantId id, BotStrategy strategy) {
}
