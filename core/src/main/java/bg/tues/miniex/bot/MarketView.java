package bg.tues.miniex.bot;

import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.Side;
import java.util.Optional;

/** Какво вижда един бот за една компания. Само за четене: оттук ботът не може да промени борсата. */
public final class MarketView {

    private final Exchange exchange;
    private final ParticipantId bot;
    private final CompanyId company;
    private final Money fairPrice;

    public MarketView(Exchange exchange, ParticipantId bot, CompanyId company, Money fairPrice) {
        this.exchange = exchange;
        this.bot = bot;
        this.company = company;
        this.fairPrice = fairPrice;
    }

    public CompanyId company() {
        return company;
    }

    /** Цената на последната сделка. */
    public Money lastPrice() {
        return exchange.lastPrice(company);
    }

    public Money fairPrice() {
        return fairPrice;
    }

    /** Най-високата цена, на която някой купува, или най-ниската, на която някой продава. */
    public Optional<Money> bestPrice(Side side) {
        return side == Side.BUY ? exchange.book(company).bestBid() : exchange.book(company).bestAsk();
    }

    /** Колко акции чакат от дадената страна точно на тази цена. */
    public long quantityAt(Side side, Money price) {
        return exchange.book(company).quantityAt(side, price);
    }

    /** Колко акции на тази цена може да плати ботът с незаключените си пари, заедно с комисионата. */
    public long affordableShares(Money price) {
        return exchange.affordableShares(bot, price);
    }

    /** Колко акции може да продаде ботът: без тези, които вече чакат в друга негова поръчка. */
    public long availableShares() {
        return exchange.account(bot).availableShares(company);
    }
}
