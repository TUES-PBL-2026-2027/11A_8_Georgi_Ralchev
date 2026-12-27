package bg.tues.miniex.application;

import bg.tues.miniex.engine.LimitOrder;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.ParticipantId;
import java.util.List;

public record CancelOrderCommand(ParticipantId participant, OrderId orderId) implements GameCommand<OrderResult> {

    @Override
    public OrderResult execute(GameState state) {
        LimitOrder order = state.exchange().cancel(participant, orderId);
        return new OrderResult(order, List.of(), List.of(), List.of(),
                List.of(state.exchange().account(participant)));
    }
}
