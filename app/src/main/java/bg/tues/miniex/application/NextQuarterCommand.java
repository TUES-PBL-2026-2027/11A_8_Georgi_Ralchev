package bg.tues.miniex.application;

import bg.tues.miniex.economy.Quarter;
import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.DividendPayment;
import bg.tues.miniex.engine.Exchange;
import java.util.List;

/** Компаниите се отчитат и плащат дивидент на всеки, който държи техни акции в този момент. */
public record NextQuarterCommand() implements GameCommand<QuarterResult> {

    @Override
    public QuarterResult execute(GameState state) {
        Exchange exchange = state.exchange();
        Quarter quarter = state.economy().nextQuarter();
        List<DividendPayment> dividends = quarter.reports().stream()
                .flatMap(report -> exchange.payDividend(report.company(), report.dividendPerShare()).stream())
                .toList();
        List<Account> paid = dividends.stream()
                .map(DividendPayment::participant)
                .distinct()
                .map(exchange::account)
                .toList();
        return new QuarterResult(quarter, dividends, paid);
    }
}
