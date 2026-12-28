package bg.tues.miniex.web;

import static java.util.Objects.requireNonNull;

import bg.tues.miniex.application.NewGame;
import bg.tues.miniex.application.UserId;
import bg.tues.miniex.economy.EventTarget;
import bg.tues.miniex.economy.SectorId;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.concurrent.ThreadLocalRandom;

/** Какво изпраща браузърът. Всяка заявка се превръща в типовете на приложението, които пазят правилата си сами. */
final class Requests {

    private Requests() {
    }

    record Register(String email, String password, String displayName) {

        Register {
            requireNonNull(email, "email");
            requireNonNull(password, "password");
            requireNonNull(displayName, "displayName");
        }
    }

    record Login(String email, String password) {

        Login {
            requireNonNull(email, "email");
            requireNonNull(password, "password");
        }
    }

    /** @param seed по желание: еднакъв seed дава еднаква икономика */
    record CreateGame(String name, BigDecimal startingCash, Long seed) {

        CreateGame {
            requireNonNull(name, "name");
            requireNonNull(startingCash, "startingCash");
        }

        NewGame by(UserId admin) {
            return new NewGame(name, admin, money(startingCash),
                    seed == null ? ThreadLocalRandom.current().nextInt() : seed);
        }
    }

    record JoinGame(String code) {

        JoinGame {
            requireNonNull(code, "code");
        }
    }

    /** @param limitPrice без нея поръчката е market */
    record PlaceOrder(long companyId, Side side, long quantity, BigDecimal limitPrice) {

        PlaceOrder {
            requireNonNull(side, "side");
        }

        OrderRequest toOrder() {
            CompanyId company = new CompanyId(companyId);
            return limitPrice == null ? OrderRequest.market(company, side, quantity)
                    : OrderRequest.limit(company, side, quantity, money(limitPrice));
        }
    }

    /** @param targetId номерът на сектора или компанията; при MARKET не се праща */
    record TriggerEvent(String title, Target target, Long targetId, BigDecimal effect, int duration) {

        TriggerEvent {
            requireNonNull(title, "title");
            requireNonNull(target, "target");
            requireNonNull(effect, "effect");
            if ((target == Target.MARKET) != (targetId == null)) {
                throw new IllegalArgumentException("targetId is needed for SECTOR and COMPANY only");
            }
        }

        EventTarget eventTarget() {
            return switch (target) {
                case MARKET -> new EventTarget.WholeMarket();
                case SECTOR -> new EventTarget.OneSector(new SectorId(targetId));
                case COMPANY -> new EventTarget.OneCompany(new CompanyId(targetId));
            };
        }

        enum Target { MARKET, SECTOR, COMPANY }
    }

    private static Money money(BigDecimal amount) {
        // Първо размерът: число като 1e999999999 би заело цялата памет, докато се закръгля.
        if (amount.precision() > 14 || Math.abs(amount.scale()) > 14 || amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("money must have at most 2 decimals: " + amount);
        }
        return new Money(amount.setScale(2, RoundingMode.UNNECESSARY));
    }
}
