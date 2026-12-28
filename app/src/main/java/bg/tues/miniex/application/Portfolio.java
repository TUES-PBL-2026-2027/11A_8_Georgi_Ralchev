package bg.tues.miniex.application;

import bg.tues.miniex.engine.Money;
import java.util.List;

/**
 * Всичко, което има един играч.
 *
 * @param reservedCash частта от парите, заключена в чакащи поръчки за покупка
 */
public record Portfolio(Money startingCash, Money cash, Money reservedCash, List<Position> positions) {

    public Portfolio {
        positions = List.copyOf(positions);
    }

    public Money netWorth() {
        return positions.stream().map(Position::value).reduce(cash, Money::plus);
    }

    /** Печалбата от началото на играта. Дивидентите и комисионите вече са в парите. */
    public Money profit() {
        return netWorth().minus(startingCash);
    }
}
