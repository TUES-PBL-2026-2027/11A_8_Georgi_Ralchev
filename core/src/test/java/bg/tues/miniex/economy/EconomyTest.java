package bg.tues.miniex.economy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Money;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Компанията печели 2.00 на акция, раздава 40% и няма нито ръст, нито случайност. */
class EconomyTest {

    private static final SectorId SECTOR = new SectorId(1);
    private static final Company COMPANY = company(1, SECTOR, "0");

    @Test
    void sharesOutPartOfTheProfitAndKeepsTheRest() {
        Quarter quarter = economy(1, "0", List.of(COMPANY), List.of()).nextQuarter();

        assertThat(quarter.number()).isEqualTo(1);
        assertThat(quarter.reports().getFirst().dividendPerShare()).isEqualByComparingTo("0.80");
        // 5.00 от преди и 1.20 нераздадени.
        assertThat(quarter.companies().getFirst().cashPerShare()).isEqualByComparingTo("6.20");
    }

    @Test
    void lossPaysNoDividendAndEatsTheCash() {
        EconomicEvent disaster = event(new EventTarget.WholeMarket(), "-0.75", 1, 1);

        Quarter quarter = economy(1, "0", List.of(COMPANY), List.of(disaster, disaster)).nextQuarter();

        assertThat(quarter.reports().getFirst().actualEps()).isEqualByComparingTo("-1.00");
        assertThat(quarter.reports().getFirst().dividendPerShare()).isEqualByComparingTo("0");
        assertThat(quarter.companies().getFirst().cashPerShare()).isEqualByComparingTo("4.00");
    }

    @Test
    void nextExpectationStartsFromTheLastResult() {
        EconomicEvent goodNews = event(new EventTarget.WholeMarket(), "0.50", 1, 1);
        Economy economy = economy(1, "0", List.of(COMPANY), List.of(goodNews));

        assertThat(economy.nextQuarter().reports().getFirst().surprise()).isEqualByComparingTo("0.50");
        QuarterReport second = economy.nextQuarter().reports().getFirst();
        assertThat(second.expectedEps()).isEqualByComparingTo("3.00");
        assertThat(second.surprise()).isEqualByComparingTo("0");
    }

    @Test
    void eventTouchesOnlyItsTargetAndOnlyWhileItLasts() {
        Company neighbour = company(2, SECTOR, "0");
        Company stranger = company(3, new SectorId(2), "0");
        List<EconomicEvent> events = List.of(
                event(new EventTarget.OneCompany(COMPANY.id()), "0.10", 2, 1),
                event(new EventTarget.OneSector(SECTOR), "0.20", 2, 1));
        Economy economy = economy(1, "0", List.of(COMPANY, neighbour, stranger), events);

        assertThat(surprises(economy.nextQuarter())).containsExactly("0.0000", "0.0000", "0.0000");
        assertThat(surprises(economy.nextQuarter())).containsExactly("0.3000", "0.2000", "0.0000");
        assertThat(surprises(economy.nextQuarter())).containsExactly("0.0000", "0.0000", "0.0000");
    }

    @Test
    void newEventIsFeltFromItsFirstQuarter() {
        Economy economy = economy(1, "0", List.of(COMPANY), List.of());
        economy.nextQuarter();

        economy.add(event(new EventTarget.OneCompany(COMPANY.id()), "-0.30", 2, 1));

        assertThat(surprises(economy.nextQuarter())).containsExactly("-0.3000");
        assertThat(surprises(economy.nextQuarter())).containsExactly("0.0000");
        assertThat(economy.concerns(new EventTarget.OneSector(new SectorId(99)))).isFalse();
    }

    @Test
    void reportChangesTheFairPrice() {
        EconomicEvent badNews = event(new EventTarget.WholeMarket(), "-0.50", 1, 1);
        Economy economy = economy(1, "0", List.of(COMPANY), List.of(badNews));
        // P/E 10 × (4 × 2.00) + 5.00
        assertThat(economy.fairPrice(COMPANY.id())).isEqualTo(Money.of("85.00"));

        economy.nextQuarter();

        // Новото тримесечие (1.00) измества най-старото, а 0.60 нераздадени отиват при парите.
        assertThat(economy.fairPrice(COMPANY.id())).isEqualTo(Money.of("75.60"));
    }

    @Test
    void unknownCompanyHasNoFairPrice() {
        Economy economy = economy(1, "0", List.of(COMPANY), List.of());

        assertThatIllegalArgumentException().isThrownBy(() -> economy.fairPrice(new CompanyId(99)));
    }

    @Test
    void sectorSwitchesItsCycle() {
        Economy economy = economy(1, "1", List.of(COMPANY), List.of());

        assertThat(economy.nextQuarter().sectors().getFirst().cycle()).isEqualTo(SectorCycle.RECESSION);
        assertThat(economy.nextQuarter().sectors().getFirst().cycle()).isEqualTo(SectorCycle.EXPANSION);
    }

    @Test
    void sameSeedGivesTheSameHistoryAndAnotherSeedDoesNot() {
        List<Company> companies = List.of(company(1, SECTOR, "0.20"));

        List<Quarter> history = tenQuarters(economy(42, "0.3", companies, List.of()));

        assertThat(tenQuarters(economy(42, "0.3", companies, List.of()))).isEqualTo(history);
        assertThat(tenQuarters(economy(43, "0.3", companies, List.of()))).isNotEqualTo(history);
    }

    @Test
    void restartDoesNotChangeTheFuture() {
        Economy economy = economy(42, "0.3", List.of(company(1, SECTOR, "0.20")), List.of());
        Quarter first = economy.nextQuarter();

        Economy restarted = new Economy(new SimpleGrowthModel(), 42, 1, first.sectors(), first.companies(), List.of());

        assertThat(restarted.nextQuarter()).isEqualTo(economy.nextQuarter());
    }

    private static List<Quarter> tenQuarters(Economy economy) {
        return Stream.generate(economy::nextQuarter).limit(10).toList();
    }

    private static List<String> surprises(Quarter quarter) {
        return quarter.reports().stream().map(report -> report.surprise().toPlainString()).toList();
    }

    private static Economy economy(long seed, String switchChance, List<Company> companies,
                                   List<EconomicEvent> events) {
        List<Sector> sectors = List.of(sector(1, switchChance), sector(2, switchChance));
        return new Economy(new SimpleGrowthModel(), seed, 0, sectors, companies, events);
    }

    private static Sector sector(long id, String switchChance) {
        return new Sector(new SectorId(id), SectorCycle.EXPANSION, BigDecimal.ZERO, new BigDecimal("-0.05"),
                new BigDecimal(switchChance), new BigDecimal("10"));
    }

    private static Company company(long id, SectorId sector, String volatility) {
        return new Company(new CompanyId(id), sector, BigDecimal.ZERO, new BigDecimal(volatility),
                new BigDecimal("0.40"), Collections.nCopies(4, new BigDecimal("2.00")), new BigDecimal("5.00"));
    }

    private static EconomicEvent event(EventTarget target, String effect, int start, int duration) {
        return new EconomicEvent(target, new BigDecimal(effect), start, duration);
    }
}
