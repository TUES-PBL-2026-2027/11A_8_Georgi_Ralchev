package bg.tues.miniex.application;

import bg.tues.miniex.bot.Bot;
import bg.tues.miniex.bot.PriceHistory;
import bg.tues.miniex.economy.Economy;
import bg.tues.miniex.engine.Exchange;
import java.util.List;

/**
 * Живото състояние на една игра в паметта. Пипа го само нишката на играта.
 *
 * @param prices цените от последните ходове на ботовете
 */
public record GameState(Exchange exchange, Economy economy, List<Bot> bots, PriceHistory prices, OrderIds orderIds) {

    // При ход на 3 секунди това е последната половин минута.
    private static final int REMEMBERED_ROUNDS = 10;

    public GameState(Exchange exchange, Economy economy, List<Bot> bots, OrderIds orderIds) {
        this(exchange, economy, List.copyOf(bots), new PriceHistory(REMEMBERED_ROUNDS), orderIds);
    }
}
