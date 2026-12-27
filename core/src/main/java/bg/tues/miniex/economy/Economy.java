package bg.tues.miniex.economy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/** Икономиката на една игра. Времето в нея върви само когато някой поиска следващото тримесечие. */
public final class Economy {

    private static final long SEED_STEP = 1_000_003;

    private final EarningsModel model;
    private final long seed;
    private final List<EconomicEvent> events;
    private int quarter;
    private List<Sector> sectors;
    private List<Company> companies;

    /** Редът на секторите и компаниите трябва да е винаги същият, защото по него се раздават случайните числа. */
    public Economy(EarningsModel model, long seed, int quarter, List<Sector> sectors, List<Company> companies,
                   List<EconomicEvent> events) {
        this.model = model;
        this.seed = seed;
        this.quarter = quarter;
        this.sectors = List.copyOf(sectors);
        this.companies = List.copyOf(companies);
        this.events = List.copyOf(events);
    }

    public int quarter() {
        return quarter;
    }

    public Quarter nextQuarter() {
        quarter++;
        RandomGenerator random = randomOf(quarter);
        sectors = sectors.stream().map(sector -> sector.inNextQuarter(random)).toList();
        var sectorsById = sectors.stream().collect(Collectors.toMap(Sector::id, Function.identity()));

        List<QuarterReport> reports = new ArrayList<>();
        List<Company> updated = new ArrayList<>();
        for (Company company : companies) {
            QuarterReport report = report(company, sectorsById.get(company.sector()), random);
            reports.add(report);
            updated.add(company.after(report));
        }
        companies = List.copyOf(updated);
        return new Quarter(quarter, sectors, companies, reports);
    }

    private QuarterReport report(Company company, Sector sector, RandomGenerator random) {
        BigDecimal eventEffect = events.stream()
                .map(event -> event.effectOn(company, quarter))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expected = model.expectedEps(company, sector);
        BigDecimal actual = model.actualEps(company, sector, eventEffect, random);
        return new QuarterReport(company.id(), quarter, expected, actual, company.dividendFor(actual));
    }

    /** Случайните числа зависят само от играта и тримесечието, затова рестарт на сървъра не ги променя. */
    private RandomGenerator randomOf(int quarter) {
        return new SplittableRandom(seed * SEED_STEP + quarter);
    }
}
