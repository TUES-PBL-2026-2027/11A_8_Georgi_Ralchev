package bg.tues.miniex.application;

import bg.tues.miniex.economy.EconomicEvent;
import bg.tues.miniex.economy.EventTarget;
import java.math.BigDecimal;

/**
 * Администраторът пуска събитие, което ще се усети от следващото тримесечие.
 *
 * @param effect   добавка към ръста на печалбите, например -0.20 за 20% по-слаб резултат
 * @param duration колко тримесечия продължава
 */
public record TriggerEventCommand(UserId admin, String title, EventTarget target, BigDecimal effect, int duration)
        implements GameCommand<EventResult> {

    public TriggerEventCommand {
        title = title.strip();
        // Проверява силата и продължителността още тук, преди командата да влезе в опашката.
        new EconomicEvent(target, effect, 1, duration);
        if (title.isEmpty() || title.length() > 100) {
            throw new IllegalArgumentException("event title must have 1 to 100 characters");
        }
    }

    @Override
    public EventResult execute(GameState state) {
        if (!state.economy().concerns(target)) {
            throw new RefusedException(Refusal.UNKNOWN_EVENT_TARGET);
        }
        EconomicEvent event = new EconomicEvent(target, effect, state.economy().quarter() + 1, duration);
        state.economy().add(event);
        return new EventResult(event, title, admin);
    }
}
