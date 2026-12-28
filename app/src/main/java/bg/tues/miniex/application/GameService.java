package bg.tues.miniex.application;

import bg.tues.miniex.economy.EventTarget;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.ParticipantId;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletionException;

/** Какво може да направи един потребител с игрите. Тук се проверява и дали има право на това. */
public final class GameService {

    private final GameCatalog catalog;
    private final GameLoops loops;

    public GameService(GameCatalog catalog, GameLoops loops) {
        this.catalog = catalog;
        this.loops = loops;
    }

    /** След рестарт на сървъра ботовете трябва да продължат във всички започнати игри. */
    public void resumeRunningGames() {
        catalog.running().forEach(loops::of);
    }

    public GameInfo create(NewGame game) {
        GameInfo created = catalog.create(game, StartingMarket.standard());
        loops.of(created.id());
        return created;
    }

    public List<GameInfo> gamesOf(UserId user) {
        return catalog.ofUser(user);
    }

    /** Който вече е вътре, просто се връща при парите и акциите си. */
    public GameInfo join(UserId user, String joinCode) {
        GameInfo game = catalog.findByCode(joinCode.strip().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new RefusedException(Refusal.UNKNOWN_GAME));
        if (catalog.participant(game.id(), user).isEmpty()) {
            try {
                run(game.id(), new JoinGameCommand(user, game.startingCash()));
            } catch (RuntimeException failure) {
                // Двойно натиснат бутон: другата заявка вече го е вкарала и базата не допуска втори път.
                if (catalog.participant(game.id(), user).isEmpty()) {
                    throw failure;
                }
            }
        }
        return game;
    }

    public OrderResult placeOrder(UserId user, GameId game, OrderRequest request) {
        return run(game, new PlaceOrderCommand(participant(user, game), request));
    }

    public OrderResult cancelOrder(UserId user, GameId game, OrderId order) {
        return run(game, new CancelOrderCommand(participant(user, game), order));
    }

    public QuarterResult nextQuarter(UserId user, GameId game) {
        requireAdmin(user, game);
        return run(game, new NextQuarterCommand());
    }

    public EventResult triggerEvent(UserId user, GameId game, String title, EventTarget target, BigDecimal effect,
                                    int duration) {
        requireAdmin(user, game);
        return run(game, new TriggerEventCommand(user, title, target, effect, duration));
    }

    public void finish(UserId user, GameId game) {
        requireAdmin(user, game);
        run(game, new FinishGameCommand());
    }

    public ParticipantId participant(UserId user, GameId game) {
        return catalog.participant(game, user).orElseThrow(() -> new RefusedException(Refusal.NOT_IN_THIS_GAME));
    }

    /** Пазара виждат играчите и администраторът на играта. */
    public GameInfo requireAccess(UserId user, GameId game) {
        GameInfo info = catalog.find(game).orElseThrow(() -> new RefusedException(Refusal.UNKNOWN_GAME));
        if (!info.admin().equals(user)) {
            participant(user, game);
        }
        return info;
    }

    private void requireAdmin(UserId user, GameId game) {
        if (!requireAccess(user, game).admin().equals(user)) {
            throw new RefusedException(Refusal.NOT_THE_ADMIN);
        }
    }

    /** Чака реда на командата в опашката и връща резултата ѝ или истинската причина за отказа. */
    private <R extends CommandResult> R run(GameId game, GameCommand<R> command) {
        try {
            return loops.of(game).submit(command).join();
        } catch (CompletionException e) {
            throw e.getCause() instanceof RuntimeException cause ? cause : e;
        }
    }
}
