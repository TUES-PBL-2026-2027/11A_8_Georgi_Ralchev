package bg.tues.miniex.application;

import bg.tues.miniex.economy.Quarter;
import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.DividendPayment;
import java.util.List;

/**
 * Какво е променило едно ново тримесечие.
 *
 * @param accounts сметките, които са получили дивидент
 */
public record QuarterResult(Quarter quarter, List<DividendPayment> dividends, List<Account> accounts)
        implements CommandResult {

    @Override
    public List<MarketEvent> events(GameId game) {
        return quarter.reports().stream().<MarketEvent>map(report -> new QuarterReported(game, report)).toList();
    }
}
