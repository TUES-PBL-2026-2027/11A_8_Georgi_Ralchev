package bg.tues.miniex.application;

import bg.tues.miniex.engine.LimitOrder;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.ParticipantId;
import java.util.List;

public record CancelOrderCommand(ParticipantId participant, OrderId orderId) implements GameCommand {

    @Override
    public CommandResult execute(GameState state) {
        LimitOrder order = state.exchange().cancel(participant, orderId);
        return new CommandResult(order, List.of(), List.of(), List.of(),
                List.of(state.exchange().account(participant)));
    }
}
