package bg.tues.miniex.economy;

import java.math.BigDecimal;

/**
 * Събитие, което никой не е очаквал, например скандал или нов голям клиент.
 *
 * @param effect добавка към ръста на печалбата, например -0.05
 */
public record EconomicEvent(EventTarget target, BigDecimal effect, int startQuarter, int durationQuarters) {

    public EconomicEvent {
        if (effect.abs().compareTo(BigDecimal.ONE) > 0 || effect.signum() == 0 || effect.stripTrailingZeros().scale() > 4) {
            throw new IllegalArgumentException("effect must be between -1 and 1 with up to 4 decimals: " + effect);
        }
        if (startQuarter < 1 || durationQuarters < 1) {
            throw new IllegalArgumentException("event must start at quarter 1 or later and last at least one quarter");
        }
    }

    BigDecimal effectOn(Company company, int quarter) {
        boolean active = quarter >= startQuarter && quarter < startQuarter + durationQuarters;
        return active && target.includes(company) ? effect : BigDecimal.ZERO;
    }
}
