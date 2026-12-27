package bg.tues.miniex.application;

import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.CashMovement;
import bg.tues.miniex.engine.Order;
import bg.tues.miniex.engine.Trade;
import java.util.List;

/**
 * Какво е променила команда за поръчка.
 *
 * @param order         поръчката, за която е била командата
 * @param matchedOrders чакалите поръчки, с които се е срещнала
 * @param accounts      сметките, в които има промяна
 */
public record OrderResult(Order order, List<? extends Order> matchedOrders, List<Trade> trades,
                          List<CashMovement> cashMovements, List<Account> accounts) implements CommandResult {

    @Override
    public List<MarketEvent> events(GameId game) {
        return trades.stream().<MarketEvent>map(trade -> new TradeExecuted(game, trade)).toList();
    }
}
