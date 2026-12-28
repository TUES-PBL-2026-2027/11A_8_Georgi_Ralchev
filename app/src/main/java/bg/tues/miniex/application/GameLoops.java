package bg.tues.miniex.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Игрите, които сървърът държи в паметта. За всяка има точно една опашка. */
public final class GameLoops implements AutoCloseable {

    private final GameRepository repository;
    private final List<MarketEventListener> listeners;
    private final Map<GameId, GameLoop> loops = new ConcurrentHashMap<>();

    public GameLoops(GameRepository repository, List<MarketEventListener> listeners) {
        this.repository = repository;
        this.listeners = List.copyOf(listeners);
    }

    /** Самата игра се зарежда от базата чак при първата ѝ команда. */
    public GameLoop of(GameId game) {
        return loops.computeIfAbsent(game, id -> new GameLoop(id, repository, listeners));
    }

    public Collection<GameLoop> all() {
        return List.copyOf(loops.values());
    }

    @Override
    public void close() {
        loops.values().forEach(GameLoop::close);
    }
}
