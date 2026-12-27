package bg.tues.miniex.economy;

import java.math.BigDecimal;
import java.util.random.RandomGenerator;

/** Как се ражда печалбата на една компания. Сменя се, без да се пипа останалата икономика. */
public interface EarningsModel {

    /** Какво чака пазарът: познава тренда, но не случайността и събитията. */
    BigDecimal expectedEps(Company company, Sector sector);

    /** Какво наистина се случва. */
    BigDecimal actualEps(Company company, Sector sector, BigDecimal eventEffect, RandomGenerator random);
}
