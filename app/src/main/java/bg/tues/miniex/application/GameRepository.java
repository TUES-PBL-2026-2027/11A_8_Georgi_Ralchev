package bg.tues.miniex.application;

/** Къде живее играта, когато не е в паметта. */
public interface GameRepository {

    GameState load(GameId game);

    /** Записва всички промени от командата или нито една от тях. */
    void save(GameId game, CommandResult result);
}
