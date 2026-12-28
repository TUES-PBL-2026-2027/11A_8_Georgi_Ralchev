package bg.tues.miniex.application;

import bg.tues.miniex.economy.SectorCycle;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.OrderStatus;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Какво може да се види в играта. Само чете: промените минават през опашката на играта. */
public interface MarketQueries {

    List<CompanyQuote> companies(GameId game);

    /** Отчетите на компанията, първо най-новият. */
    List<Report> reports(GameId game, CompanyId company);

    Book book(GameId game, CompanyId company);

    /** Последните свещи, първо най-старата. */
    List<Candle> candles(GameId game, CompanyId company, int minutes);

    /** Последните поръчки на участника, първо най-новата. */
    List<OrderLine> orders(ParticipantId participant, boolean onlyOpen);

    Portfolio portfolio(ParticipantId participant);

    /** Само хората. Ботовете започват с почти целия пазар и сравнението с тях няма смисъл. */
    List<Standing> leaderboard(GameId game);

    /** @param priceToEarnings колко пъти годишната печалба струва акцията; празно при загуба */
    record CompanyQuote(CompanyId id, String ticker, String name, String sector, SectorCycle cycle, Money lastPrice,
                        BigDecimal yearlyEps, BigDecimal cashPerShare, Optional<BigDecimal> priceToEarnings) {
    }

    record Report(int quarter, BigDecimal expectedEps, BigDecimal actualEps, BigDecimal surprise,
                  BigDecimal dividendPerShare) {
    }

    record Book(List<Level> bids, List<Level> asks) {
    }

    record Level(Money price, long quantity) {
    }

    record Candle(Instant start, Money open, Money high, Money low, Money close, long volume) {
    }

    /** @param limitPrice празно при market поръчка */
    record OrderLine(OrderId id, String ticker, Side side, Optional<Money> limitPrice, long quantity, long filled,
                     OrderStatus status, Instant createdAt) {
    }

    record Standing(int place, String name, Money netWorth) {
    }
}
