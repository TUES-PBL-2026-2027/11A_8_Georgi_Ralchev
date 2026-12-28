package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.GameId;
import bg.tues.miniex.application.NewGame;
import bg.tues.miniex.application.StartingMarket;
import bg.tues.miniex.application.StartingMarket.NewBot;
import bg.tues.miniex.application.StartingMarket.NewCompany;
import bg.tues.miniex.application.StartingMarket.NewSector;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Записва нова игра с целия ѝ пазар: сектори, компании, история на печалбите и ботове. */
final class GameCreator {

    // Без 0, O, 1 и I, защото кодът се казва на глас и се преписва на ръка.
    private static final String CODE_LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final String GAME = """
            INSERT INTO games (name, join_code, admin_id, status, starting_cash, random_seed)
            VALUES (?, ?, ?, 'RUNNING', ?, ?) RETURNING id
            """;

    private static final String SECTOR = """
            INSERT INTO sectors (game_id, name, cycle, growth_expansion, growth_recession, switch_chance, fair_pe)
            VALUES (?, ?, ?::sector_cycle, ?, ?, ?, ?) RETURNING id
            """;

    private static final String COMPANY = """
            INSERT INTO companies (game_id, sector_id, ticker, name, shares_outstanding, company_growth, volatility,
                                   payout_ratio, cash_per_share, initial_price)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
            """;

    private static final String REPORT = """
            INSERT INTO quarter_reports (company_id, quarter_no, expected_eps, actual_eps, dividend_per_share)
            VALUES (?, ?, ?, ?, ?)
            """;

    private static final String BOT = """
            INSERT INTO participants (game_id, bot_type, bot_name, cash) VALUES (?, ?::bot_type, ?, ?) RETURNING id
            """;

    private static final String DEPOSIT = """
            INSERT INTO ledger_entries (participant_id, amount, reason) VALUES (?, ?, 'INITIAL_DEPOSIT')
            """;

    private static final String HOLDING = """
            INSERT INTO holdings (participant_id, company_id, game_id, quantity) VALUES (?, ?, ?, ?)
            """;

    private final Sql sql;

    GameCreator(Sql sql) {
        this.sql = sql;
    }

    GameId create(NewGame game, StartingMarket market) throws SQLException {
        long id = sql.insert(GAME, game.name(), freeCode(), game.admin().value(), game.startingCash().amount(),
                game.seed());
        List<Long> companies = new ArrayList<>();
        for (NewSector sector : market.sectors()) {
            long sectorId = sql.insert(SECTOR, id, sector.name(), sector.cycle().name(), sector.expansionGrowth(),
                    sector.recessionGrowth(), sector.switchChance(), sector.fairPe());
            for (NewCompany company : sector.companies()) {
                companies.add(addCompany(id, sectorId, sector, company));
            }
        }
        for (NewBot bot : market.bots()) {
            addBot(id, bot, companies);
        }
        return new GameId(id);
    }

    private long addCompany(long game, long sectorId, NewSector sector, NewCompany company) throws SQLException {
        long id = sql.insert(COMPANY, game, sectorId, company.ticker(), company.name(),
                StartingMarket.SHARES_PER_COMPANY, company.growth(), company.volatility(), company.payoutRatio(),
                company.cashPerShare(), sector.openingPrice(company).amount());
        // Историята преди старта: четирите тримесечия до нулевото, без изненади.
        int quarter = 1 - company.lastYearEps().size();
        for (BigDecimal eps : company.lastYearEps()) {
            BigDecimal dividend = eps.multiply(company.payoutRatio()).setScale(4, RoundingMode.DOWN);
            sql.update(REPORT, id, quarter++, eps, eps, dividend);
        }
        return id;
    }

    private void addBot(long game, NewBot bot, List<Long> companies) throws SQLException {
        long id = sql.insert(BOT, game, bot.type().name(), bot.name(), bot.cash().amount());
        sql.update(DEPOSIT, id, bot.cash().amount());
        for (long company : companies) {
            sql.update(HOLDING, id, company, game, StartingMarket.SHARES_PER_COMPANY * bot.percent() / 100);
        }
    }

    private String freeCode() throws SQLException {
        String code;
        do {
            code = RANDOM.ints(CODE_LENGTH, 0, CODE_LETTERS.length())
                    .collect(StringBuilder::new, (text, i) -> text.append(CODE_LETTERS.charAt(i)), StringBuilder::append)
                    .toString();
        } while (sql.first("SELECT 1 FROM games WHERE join_code = ?", row -> true, code).isPresent());
        return code;
    }
}
