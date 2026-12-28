package bg.tues.miniex.application;

import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.ParticipantId;

/** Раздава нови номера, които не се повтарят и между отделните игри. */
public interface IdGenerator {

    /** Всеки следващ номер е по-голям, защото по него се познава коя поръчка е била първа. */
    OrderId nextOrder();

    ParticipantId nextParticipant();
}
