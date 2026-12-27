package bg.tues.miniex.economy;

import java.math.BigDecimal;
import java.util.random.RandomGenerator;

/**
 * Сектор, който минава през подеми и рецесии.
 *
 * @param expansionGrowth ръст на печалбите за тримесечие при подем, например 0.03 за 3%
 * @param recessionGrowth ръст при рецесия, обикновено отрицателен
 * @param switchChance    шансът цикълът да се смени в началото на тримесечието
 * @param fairPe          колко годишни печалби е нормално да се платят за компания от този сектор
 */
public record Sector(SectorId id, SectorCycle cycle, BigDecimal expansionGrowth, BigDecimal recessionGrowth,
                     BigDecimal switchChance, BigDecimal fairPe) {

    public BigDecimal growth() {
        return cycle == SectorCycle.EXPANSION ? expansionGrowth : recessionGrowth;
    }

    Sector inNextQuarter(RandomGenerator random) {
        boolean switches = random.nextDouble() < switchChance.doubleValue();
        return switches
                ? new Sector(id, cycle.opposite(), expansionGrowth, recessionGrowth, switchChance, fairPe)
                : this;
    }
}
