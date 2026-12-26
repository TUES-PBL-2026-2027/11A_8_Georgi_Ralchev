package bg.tues.miniex.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class AccountTest {

    private static final CompanyId COMPANY = new CompanyId(1);

    private final Account account = new Account(new ParticipantId(1), Money.of("1000.00"));

    @Test
    void reservedCashCannotBeSpentTwice() {
        account.reserveCash(Money.of("612.06"));

        assertThat(account.cash()).isEqualTo(Money.of("1000.00"));
        assertThat(account.availableCash()).isEqualTo(Money.of("387.94"));
        assertThatThrownBy(() -> account.withdraw(Money.of("387.95"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> account.reserveCash(Money.of("387.95"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void releasedCashIsAvailableAgain() {
        account.reserveCash(Money.of("600.00"));
        account.releaseCash(Money.of("600.00"));

        assertThat(account.availableCash()).isEqualTo(Money.of("1000.00"));
        assertThatThrownBy(() -> account.releaseCash(Money.of("0.01"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void reservedSharesCannotBeSoldTwice() {
        account.addShares(COMPANY, 50);
        account.reserveShares(COMPANY, 40);

        assertThat(account.shares(COMPANY)).isEqualTo(50);
        assertThat(account.availableShares(COMPANY)).isEqualTo(10);
        assertThatThrownBy(() -> account.removeShares(COMPANY, 11)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsNegativeAmounts() {
        Money negative = Money.of("-1.00");

        assertThatThrownBy(() -> account.deposit(negative)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> account.withdraw(negative)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Account(new ParticipantId(2), negative))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
