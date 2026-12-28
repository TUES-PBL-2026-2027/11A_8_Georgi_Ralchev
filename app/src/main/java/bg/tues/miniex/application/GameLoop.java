package bg.tues.miniex.application;

import bg.tues.miniex.engine.OrderRejectedException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** „Касата“ на една игра: командите чакат на опашка и една нишка ги изпълнява една по една. */
public final class GameLoop implements AutoCloseable {

    private static final Logger LOG = System.getLogger(GameLoop.class.getName());

    private final GameId game;
    private final GameRepository repository;
    private final List<MarketEventListener> listeners;
    // Една нишка с опашка пред нея. Затова играта в паметта няма нужда от заключвания.
    private final ExecutorService queue;
    private GameState state;

    public GameLoop(GameId game, GameRepository repository, List<MarketEventListener> listeners) {
        this.game = game;
        this.repository = repository;
        this.listeners = List.copyOf(listeners);
        this.queue = Executors.newSingleThreadExecutor(task -> new Thread(task, "game-" + game.value()));
    }

    /** Нарежда командата на опашката. Резултатът или отказът идва, когато ѝ дойде редът. */
    public <R extends CommandResult> CompletableFuture<R> submit(GameCommand<R> command) {
        return CompletableFuture.supplyAsync(() -> process(command), queue);
    }

    private <R extends CommandResult> R process(GameCommand<R> command) {
        R result = executeAndSave(command);
        // Събитията тръгват чак след записа: никой не вижда сделка, която не е в базата.
        result.events(game).forEach(this::publish);
        return result;
    }

    private <R extends CommandResult> R executeAndSave(GameCommand<R> command) {
        try {
            if (state == null) {
                state = repository.load(game);
            }
            // Проверката е тук, а не при подаването: играта може да приключи, докато командата чака реда си.
            if (state.exchange().isClosed()) {
                throw new RefusedException(Refusal.GAME_FINISHED);
            }
            R result = command.execute(state);
            repository.save(game, result);
            return result;
        } catch (OrderRejectedException | RefusedException rejected) {
            throw rejected;
        } catch (RuntimeException failure) {
            // Паметта може вече да се различава от базата. Следващата команда ще зареди играта наново.
            state = null;
            throw failure;
        }
    }

    private void publish(MarketEvent event) {
        for (MarketEventListener listener : listeners) {
            try {
                listener.onEvent(event);
            } catch (RuntimeException failure) {
                LOG.log(Level.ERROR, "listener failed on " + event, failure);
            }
        }
    }

    /** Спира приемането на команди и изчаква вече наредените. */
    @Override
    public void close() {
        queue.close();
    }
}
