package bg.tues.miniex.application;

import bg.tues.miniex.economy.QuarterReport;

public record QuarterReported(GameId game, QuarterReport report) implements MarketEvent {
}
