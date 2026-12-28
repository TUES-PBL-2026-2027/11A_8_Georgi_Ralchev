package bg.tues.miniex.application;

import bg.tues.miniex.bot.BotType;
import bg.tues.miniex.economy.FairPrice;
import bg.tues.miniex.economy.SectorCycle;
import bg.tues.miniex.engine.Money;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

/** Готовият шаблон за нова игра: сектори, компании и ботове, които притежават всички акции. */
public record StartingMarket(List<NewSector> sectors, List<NewBot> bots) {

    public static final long SHARES_PER_COMPANY = 10_000;

    public static StartingMarket standard() {
        return new StartingMarket(
                List.of(new NewSector("Технологии", SectorCycle.EXPANSION, part("0.03"), part("-0.02"), part("0.15"),
                                part("22"), List.of(
                                company("NOVA", "Нова Софт", "0.01", "0.15", "0.20", "4", "0.49 0.50 0.51 0.52"),
                                company("PIXL", "Пиксел Медия", "0.005", "0.25", "0", "2", "0.33 0.35 0.36 0.37"))),
                        new NewSector("Енергетика", SectorCycle.RECESSION, part("0.015"), part("-0.01"), part("0.10"),
                                part("12"), List.of(
                                company("VOLT", "Волт Енерджи", "0", "0.08", "0.60", "6", "0.54 0.55 0.55 0.56"),
                                company("SOLR", "Солар Груп", "0.01", "0.18", "0.30", "3", "0.40 0.42 0.41 0.43"))),
                        new NewSector("Храни", SectorCycle.EXPANSION, part("0.012"), part("-0.005"), part("0.08"),
                                part("15"), List.of(
                                company("MLKO", "Млечен път", "0.002", "0.05", "0.50", "5", "0.60 0.60 0.61 0.62"),
                                company("HLQB", "Златен хляб", "0", "0.07", "0.40", "2", "0.30 0.31 0.31 0.32")))),
                List.of(new NewBot(BotType.MARKET_MAKER, "Маркет мейкър", 40, Money.of("900000.00")),
                        new NewBot(BotType.VALUE, "Стойностен бот", 50, Money.of("900000.00")),
                        new NewBot(BotType.TREND, "Тренд бот", 5, Money.of("120000.00")),
                        new NewBot(BotType.NOISE, "Случаен бот", 5, Money.of("120000.00"))));
    }

    private static NewCompany company(String ticker, String name, String growth, String volatility, String payout,
                                      String cashPerShare, String lastYearEps) {
        return new NewCompany(ticker, name, part(growth), part(volatility), part(payout), part(cashPerShare),
                Stream.of(lastYearEps.split(" ")).map(StartingMarket::part).toList());
    }

    private static BigDecimal part(String value) {
        return new BigDecimal(value);
    }

    public record NewSector(String name, SectorCycle cycle, BigDecimal expansionGrowth, BigDecimal recessionGrowth,
                            BigDecimal switchChance, BigDecimal fairPe, List<NewCompany> companies) {

        /** Играта тръгва от справедливите цени, за да не започва с подарък за най-бързия. */
        public Money openingPrice(NewCompany company) {
            return FairPrice.of(fairPe, company.lastYearEps(), company.cashPerShare());
        }
    }

    /** @param lastYearEps печалбата на акция от четирите тримесечия преди старта, първо най-старото */
    public record NewCompany(String ticker, String name, BigDecimal growth, BigDecimal volatility,
                             BigDecimal payoutRatio, BigDecimal cashPerShare, List<BigDecimal> lastYearEps) {
    }

    /** @param percent каква част от акциите на всяка компания държи в началото */
    public record NewBot(BotType type, String name, int percent, Money cash) {
    }
}
