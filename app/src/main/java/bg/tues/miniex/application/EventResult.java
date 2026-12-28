package bg.tues.miniex.application;

import bg.tues.miniex.economy.EconomicEvent;
import java.util.List;

public record EventResult(EconomicEvent event, String title, UserId admin) implements CommandResult {

    @Override
    public List<MarketEvent> events(GameId game) {
        return List.of(new EventAnnounced(game, title, event));
    }
}
