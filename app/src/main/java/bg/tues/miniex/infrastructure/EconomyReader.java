package bg.tues.miniex.infrastructure;

import bg.tues.miniex.economy.Company;
import bg.tues.miniex.economy.EconomicEvent;
import bg.tues.miniex.economy.Economy;
import bg.tues.miniex.economy.EventTarget;
import bg.tues.miniex.economy.Sector;
import bg.tues.miniex.economy.SectorCycle;
import bg.tues.miniex.economy.SectorId;
import bg.tues.miniex.economy.SimpleGrowthModel;
import bg.tues.miniex.engine.CompanyId;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** Построява икономиката на една игра в паметта от записаното в базата. */
final class EconomyReader {

    private static final String CLOCK = "SELECT current_quarter, random_seed FROM games WHERE id = ?";

    // Случайните числа се раздават по реда на редовете, затова той трябва да е винаги същият.
    private static final String SECTORS = """
            SELECT id, cycle, growth_expansion, growth_recession, switch_chance, fair_pe
            FROM sectors
            WHERE game_id = ?
            ORDER BY id
            """;

    private static final String COMPANIES = """
            SELECT c.id, c.sector_id, c.company_growth, c.volatility, c.payout_ratio, c.cash_per_share,
                   (SELECT array_agg(r.actual_eps ORDER BY r.quarter_no)
                    FROM (SELECT quarter_no, actual_eps FROM quarter_reports
                          WHERE company_id = c.id
                          ORDER BY quarter_no DESC
                          LIMIT 4) r) AS last_year_eps
            FROM companies c
            WHERE c.game_id = ?
            ORDER BY c.id
            """;

    private static final String EVENTS = """
            SELECT target, sector_id, company_id, effect, start_quarter, duration_quarters
            FROM economic_events
            WHERE game_id = ?
            """;

    private final GameRows rows;

    EconomyReader(GameRows rows) {
        this.rows = rows;
    }

    Economy read() throws SQLException {
        List<Sector> sectors = rows.list(SECTORS, EconomyReader::sector);
        List<Company> companies = rows.list(COMPANIES, EconomyReader::company);
        List<EconomicEvent> events = rows.list(EVENTS, EconomyReader::event);
        return rows.game(CLOCK, row -> new Economy(new SimpleGrowthModel(), row.getLong("random_seed"),
                row.getInt("current_quarter"), sectors, companies, events));
    }

    private static Sector sector(ResultSet row) throws SQLException {
        return new Sector(new SectorId(row.getLong("id")), SectorCycle.valueOf(row.getString("cycle")),
                row.getBigDecimal("growth_expansion"), row.getBigDecimal("growth_recession"),
                row.getBigDecimal("switch_chance"), row.getBigDecimal("fair_pe"));
    }

    private static Company company(ResultSet row) throws SQLException {
        return new Company(new CompanyId(row.getLong("id")), new SectorId(row.getLong("sector_id")),
                row.getBigDecimal("company_growth"), row.getBigDecimal("volatility"),
                row.getBigDecimal("payout_ratio"), List.of((BigDecimal[]) row.getArray("last_year_eps").getArray()),
                row.getBigDecimal("cash_per_share"));
    }

    private static EconomicEvent event(ResultSet row) throws SQLException {
        return new EconomicEvent(target(row), row.getBigDecimal("effect"), row.getInt("start_quarter"),
                row.getInt("duration_quarters"));
    }

    private static EventTarget target(ResultSet row) throws SQLException {
        String target = row.getString("target");
        return switch (target) {
            case "MARKET" -> new EventTarget.WholeMarket();
            case "SECTOR" -> new EventTarget.OneSector(new SectorId(row.getLong("sector_id")));
            case "COMPANY" -> new EventTarget.OneCompany(new CompanyId(row.getLong("company_id")));
            default -> throw new IllegalStateException("unknown event target " + target);
        };
    }
}
