package bg.tues.miniex.application;

/** Нещо, което вече се е случило в играта и е записано. */
public sealed interface MarketEvent permits TradeExecuted, QuarterReported, EventAnnounced, GameFinished {

    GameId game();
}
