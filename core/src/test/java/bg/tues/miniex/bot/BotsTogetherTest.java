package bg.tues.miniex.bot;

import static org.assertj.core.api.Assertions.assertThat;

import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.Commission;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.Order;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.PriceBand;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Маркет мейкър и бот за стойност сами на борсата. Преди отчета цената и справедливата цена са 33.00. */
class BotsTogetherTest {

    private static final CompanyId COMPANY = new CompanyId(1);
    private static final ParticipantId MAKER = new ParticipantId(1);
    private static final ParticipantId VALUE = new ParticipantId(2);

    private final BotStrategy maker =
            new MarketMakerStrategy(new BigDecimal("0.01"), 20, 1000, 500, new BigDecimal("0.05"));
    private final BotStrategy value = new ValueStrategy(new BigDecimal("0.10"), 20);
    private final Exchange exchange =
            new Exchange(new Commission(new BigDecimal("0.001")), new PriceBand(new BigDecimal("0.20")));
    private final List<Order> makerOrders = new ArrayList<>();
    private long nextOrderId = 1;

    @BeforeEach
    void openMarket() {
        for (ParticipantId bot : List.of(MAKER, VALUE)) {
            Account account = new Account(bot, Money.of("100000.00"));
            account.addShares(COMPANY, 1000);
            exchange.open(account);
        }
        exchange.list(COMPANY, Money.of("33.00"));
    }

    @Test
    void priceStaysWhileItIsFair() {
        assertThat(priceAfter(50, "33.00")).isEqualTo(Money.of("33.00"));
    }

    @Test
    void priceFallsAfterABadReportAndSettlesNearTheNewFairPrice() {
        Money price = priceAfter(50, "27.00");

        // Ботът за стойност спира, щом следващата оферта на маркет мейкъра е под 29.70 (27.00 + 10%).
        assertThat(price.amount()).isBetween(new BigDecimal("28.00"), new BigDecimal("30.00"));
        assertThat(priceAfter(50, "27.00")).isEqualTo(price);
    }

    @Test
    void priceRisesAfterAGoodReportAndSettlesNearTheNewFairPrice() {
        Money price = priceAfter(50, "40.00");

        assertThat(price.amount()).isBetween(new BigDecimal("35.50"), new BigDecimal("37.50"));
        assertThat(priceAfter(50, "40.00")).isEqualTo(price);
    }

    private Money priceAfter(int rounds, String fairPrice) {
        for (int i = 0; i < rounds; i++) {
            cancelMakerOrders();
            makerOrders.addAll(place(MAKER, maker, fairPrice));
            place(VALUE, value, fairPrice);
        }
        return exchange.lastPrice(COMPANY);
    }

    private void cancelMakerOrders() {
        makerOrders.stream().filter(order -> order.status().isActive())
                .forEach(order -> exchange.cancel(MAKER, order.id()));
        makerOrders.clear();
    }

    private List<Order> place(ParticipantId bot, BotStrategy strategy, String fairPrice) {
        List<OrderRequest> requests =
                strategy.decide(new MarketView(exchange, bot, COMPANY, Money.of(fairPrice)));
        List<Order> orders = requests.stream()
                .map(request -> request.toOrder(new OrderId(nextOrderId++), bot)).toList();
        orders.forEach(exchange::place);
        return orders;
    }
}
