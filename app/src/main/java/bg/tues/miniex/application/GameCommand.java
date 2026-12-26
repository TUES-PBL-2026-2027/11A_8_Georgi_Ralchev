package bg.tues.miniex.application;

/** Едно желание за промяна в играта, което чака реда си в опашката. */
@FunctionalInterface
public interface GameCommand {

    CommandResult execute(GameState state);
}
