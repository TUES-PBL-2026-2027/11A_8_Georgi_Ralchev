package bg.tues.miniex.application;

import java.util.List;

/** @param cancelled поръчките, които още са чакали в края на играта */
public record FinishResult(List<OrderResult> cancelled) implements CommandResult {

    @Override
    public List<MarketEvent> events(GameId game) {
        return List.of(new GameFinished(game));
    }
}
