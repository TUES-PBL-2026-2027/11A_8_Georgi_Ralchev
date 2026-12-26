package bg.tues.miniex.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MarketRulesTest {

    @Test
    void commissionIsAShareOfTheValueRoundedDown() {
        Commission commission = new Commission(new BigDecimal("0.0010"));

        assertThat(commission.on(Money.of("485.00"))).isEqualTo(Money.of("0.48"));
        assertThat(commission.addTo(Money.of("1000.00"))).isEqualTo(Money.of("1001.00"));
    }

    @Test
    void buyingInSmallPartsNeverCostsMoreThanWasLocked() {
        ParticipantId buyer = new ParticipantId(1);
        ParticipantId seller = new ParticipantId(2);
        CompanyId company = new CompanyId(1);
        Account buyerAccount = new Account(buyer, Money.of("300.30"));
        Account sellerAccount = new Account(seller, Money.ZERO);
        sellerAccount.addShares(company, 60);
        Exchange exchange = new Exchange(new Commission(new BigDecimal("0.0010")), new PriceBand(BigDecimal.ONE));
        exchange.open(buyerAccount);
        exchange.open(sellerAccount);
        exchange.list(company, Money.of("5.00"));

        // Всичките пари на купувача са заключени, после поръчката се изпълнява акция по акция.
        exchange.place(new LimitOrder(new OrderId(1), buyer, company, Side.BUY, 60, Money.of("5.00")));
        for (long id = 2; id <= 61; id++) {
            exchange.place(new MarketOrder(new OrderId(id), seller, company, Side.SELL, 1));
        }

        assertThat(buyerAccount.shares(company)).isEqualTo(60);
        assertThat(buyerAccount.reservedCash()).isEqualTo(Money.ZERO);
    }

    @Test
    void priceBandIncludesItsEdges() {
        PriceBand band = new PriceBand(new BigDecimal("0.20"));
        Money last = Money.of("10.00");

        assertThat(band.allows(Money.of("8.00"), last)).isTrue();
        assertThat(band.allows(Money.of("12.00"), last)).isTrue();
        assertThat(band.allows(Money.of("7.99"), last)).isFalse();
        assertThat(band.allows(Money.of("12.01"), last)).isFalse();
    }
}
