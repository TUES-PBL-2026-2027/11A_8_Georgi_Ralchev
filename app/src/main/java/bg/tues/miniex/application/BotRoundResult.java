package bg.tues.miniex.application;

import java.util.List;

/**
 * Какво е променил един ход на ботовете.
 *
 * @param withdrawn старите оферти, които ботовете са махнали
 * @param placed    новите им поръчки, по реда на пускане
 */
public record BotRoundResult(List<OrderResult> withdrawn, List<OrderResult> placed) implements CommandResult {

    @Override
    public List<MarketEvent> events(GameId game) {
        return placed.stream().flatMap(result -> result.events(game).stream()).toList();
    }
}
