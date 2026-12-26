package bg.tues.miniex.application;

import bg.tues.miniex.engine.Trade;

public record TradeExecuted(GameId game, Trade trade) implements MarketEvent {
}
