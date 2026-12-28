package bg.tues.miniex.application;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Duration;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Часовникът на ботовете: през няколко секунди нарежда по един техен ход във всяка игра. */
public final class BotScheduler implements AutoCloseable {

    private static final Logger LOG = System.getLogger(BotScheduler.class.getName());

    private final Supplier<Collection<GameLoop>> games;
    private final ScheduledExecutorService clock = Executors.newSingleThreadScheduledExecutor(
            task -> new Thread(task, "bot-clock"));

    public BotScheduler(Supplier<Collection<GameLoop>> games) {
        this.games = games;
    }

    /** Паузата се брои от края на предишния ход, затова при бавна база ходовете не се трупат в опашката. */
    public void start(Duration pause) {
        clock.scheduleWithFixedDelay(this::playRound, pause.toMillis(), pause.toMillis(), TimeUnit.MILLISECONDS);
    }

    private void playRound() {
        try {
            CompletableFuture<?>[] rounds = games.get().stream().map(BotScheduler::playIn)
                    .toArray(CompletableFuture<?>[]::new);
            CompletableFuture.allOf(rounds).join();
        } catch (RuntimeException failure) {
            // Излязла навън грешка би спряла часовника завинаги.
            LOG.log(Level.ERROR, "bot round failed", failure);
        }
    }

    /** Грешка в една игра не бива да спира ботовете в останалите. */
    private static CompletableFuture<?> playIn(GameLoop loop) {
        return loop.submit(new BotRoundCommand()).exceptionally(failure -> {
            // Отказ значи, че играта е приключила. Това не е грешка.
            if (!(failure.getCause() instanceof RefusedException)) {
                LOG.log(Level.ERROR, "bot round failed", failure);
            }
            return null;
        });
    }

    @Override
    public void close() {
        clock.close();
    }
}
