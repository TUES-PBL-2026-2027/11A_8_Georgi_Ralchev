package bg.tues.miniex.application;

/**
 * Едно желание за промяна в играта, което чака реда си в опашката.
 *
 * @param <R> какво връща командата
 */
@FunctionalInterface
public interface GameCommand<R extends CommandResult> {

    R execute(GameState state);
}
