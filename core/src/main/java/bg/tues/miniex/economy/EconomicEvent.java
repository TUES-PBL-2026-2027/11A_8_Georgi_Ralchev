package bg.tues.miniex.economy;

import java.math.BigDecimal;

/**
 * Събитие, което никой не е очаквал, например скандал или нов голям клиент.
 *
 * @param effect добавка към ръста на печалбата, например -0.05
 */
public record EconomicEvent(EventTarget target, BigDecimal effect, int startQuarter, int durationQuarters) {

    BigDecimal effectOn(Company company, int quarter) {
        boolean active = quarter >= startQuarter && quarter < startQuarter + durationQuarters;
        return active && target.includes(company) ? effect : BigDecimal.ZERO;
    }
}
