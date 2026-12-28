package bg.tues.miniex.application;

import bg.tues.miniex.engine.Account;
import java.util.List;

public record JoinResult(UserId user, Account account) implements CommandResult {

    @Override
    public List<MarketEvent> events(GameId game) {
        return List.of();
    }
}
