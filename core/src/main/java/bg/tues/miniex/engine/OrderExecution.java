package bg.tues.miniex.engine;

import java.util.List;

/** Всичко, което приета поръчка е променила на борсата. */
public record OrderExecution(Order order, List<LimitOrder> matchedOrders, List<Trade> trades,
                             List<CashMovement> cashMovements) {

    public OrderExecution {
        matchedOrders = List.copyOf(matchedOrders);
        trades = List.copyOf(trades);
        cashMovements = List.copyOf(cashMovements);
    }
}
