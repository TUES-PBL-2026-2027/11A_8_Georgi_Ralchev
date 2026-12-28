package bg.tues.miniex.application;

import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.Order;
import bg.tues.miniex.engine.OrderExecution;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.ParticipantId;
import java.util.List;
import java.util.stream.Stream;

public record PlaceOrderCommand(ParticipantId participant, OrderRequest request) implements GameCommand<OrderResult> {

    @Override
    public OrderResult execute(GameState state) {
        Exchange exchange = state.exchange();
        // Номерът се взима тук, в нишката на играта, затова редът на номерата е редът на изпълнение.
        OrderExecution execution = exchange.place(request.toOrder(state.ids().nextOrder(), participant));
        return new OrderResult(execution.order(), execution.matchedOrders(), execution.trades(),
                execution.cashMovements(), changedAccounts(exchange, execution));
    }

    private static List<Account> changedAccounts(Exchange exchange, OrderExecution execution) {
        return Stream.concat(Stream.of(execution.order()), execution.matchedOrders().stream())
                .map(Order::participant)
                .distinct()
                .map(exchange::account)
                .toList();
    }
}
