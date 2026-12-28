package bg.tues.miniex.application;

import bg.tues.miniex.economy.EconomicEvent;

/** Новината е излязла, но в отчетите ще се види чак от началното си тримесечие. */
public record EventAnnounced(GameId game, String title, EconomicEvent event) implements MarketEvent {
}
