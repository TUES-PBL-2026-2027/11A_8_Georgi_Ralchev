package bg.tues.miniex.application;

import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.CashMovement;
import bg.tues.miniex.engine.Order;
import bg.tues.miniex.engine.Trade;
import java.util.List;

/**
 * Всичко, което една команда е променила и трябва да се запише заедно.
 *
 * @param order         поръчката, за която е била командата
 * @param matchedOrders чакалите поръчки, с които се е срещнала
 * @param accounts      сметките, в които има промяна
 */
public record CommandResult(Order order, List<? extends Order> matchedOrders, List<Trade> trades,
                            List<CashMovement> cashMovements, List<Account> accounts) {
}
