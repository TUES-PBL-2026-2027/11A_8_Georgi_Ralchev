package bg.tues.miniex.application;

import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.Money;

/** Нов играч получава сметка с началните пари. Минава през опашката, защото борсата трябва да го познава. */
public record JoinGameCommand(UserId user, Money startingCash) implements GameCommand<JoinResult> {

    @Override
    public JoinResult execute(GameState state) {
        Account account = new Account(state.ids().nextParticipant(), startingCash);
        state.exchange().open(account);
        return new JoinResult(user, account);
    }
}
