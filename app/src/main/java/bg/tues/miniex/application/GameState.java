package bg.tues.miniex.application;

import bg.tues.miniex.economy.Economy;
import bg.tues.miniex.engine.Exchange;

/** Живото състояние на една игра в паметта. Пипа го само нишката на играта. */
public record GameState(Exchange exchange, Economy economy, OrderIds orderIds) {
}
