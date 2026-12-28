package bg.tues.miniex.application;

import bg.tues.miniex.engine.ParticipantId;
import java.util.List;
import java.util.Optional;

/** Кои игри има и кой участва в тях. */
public interface GameCatalog {

    GameInfo create(NewGame game, StartingMarket market);

    Optional<GameInfo> find(GameId id);

    Optional<GameInfo> findByCode(String joinCode);

    /** Игрите, в които потребителят е играч или администратор. */
    List<GameInfo> ofUser(UserId user);

    List<GameId> running();

    Optional<ParticipantId> participant(GameId game, UserId user);
}
