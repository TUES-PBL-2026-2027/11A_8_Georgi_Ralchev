package bg.tues.miniex.application;

import bg.tues.miniex.engine.LimitOrder;
import java.util.ArrayList;
import java.util.List;

/** Край на играта: чакащите поръчки се отменят, борсата затваря и класацията вече е окончателна. */
public record FinishGameCommand() implements GameCommand<FinishResult> {

    @Override
    public FinishResult execute(GameState state) {
        List<OrderResult> cancelled = new ArrayList<>();
        for (LimitOrder order : state.exchange().waitingOrders()) {
            cancelled.add(new CancelOrderCommand(order.participant(), order.id()).execute(state));
        }
        state.exchange().close();
        return new FinishResult(cancelled);
    }
}
