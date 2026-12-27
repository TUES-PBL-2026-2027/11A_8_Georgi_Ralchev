package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.GameId;
import bg.tues.miniex.application.QuarterResult;
import bg.tues.miniex.economy.Company;
import bg.tues.miniex.economy.Quarter;
import bg.tues.miniex.economy.QuarterReport;
import bg.tues.miniex.economy.Sector;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.DividendPayment;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Записва едно ново тримесечие: часовника на играта, секторите, отчетите и дивидентите. */
final class QuarterWriter {

    private static final String UPDATE_CLOCK = "UPDATE games SET current_quarter = ? WHERE id = ?";

    private static final String UPDATE_CYCLE = "UPDATE sectors SET cycle = ?::sector_cycle WHERE id = ?";

    private static final String UPDATE_COMPANY_CASH = "UPDATE companies SET cash_per_share = ? WHERE id = ?";

    private static final String INSERT_REPORT = """
            INSERT INTO quarter_reports (company_id, quarter_no, expected_eps, actual_eps, dividend_per_share)
            VALUES (?, ?, ?, ?, ?)
            RETURNING id
            """;

    private static final String INSERT_DIVIDEND = """
            INSERT INTO ledger_entries (participant_id, amount, reason, report_id)
            VALUES (?, ?, 'DIVIDEND', ?)
            """;

    private final Connection connection;
    private final GameId game;

    QuarterWriter(Connection connection, GameId game) {
        this.connection = connection;
        this.game = game;
    }

    void write(QuarterResult result) throws SQLException {
        Quarter quarter = result.quarter();
        updateClock(quarter.number());
        updateCycles(quarter.sectors());
        updateCompanyCash(quarter.companies());
        insertDividends(result.dividends(), insertReports(quarter.reports()));
    }

    private void updateClock(int quarter) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(UPDATE_CLOCK)) {
            statement.setInt(1, quarter);
            statement.setLong(2, game.value());
            statement.executeUpdate();
        }
    }

    private void updateCycles(List<Sector> sectors) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(UPDATE_CYCLE)) {
            for (Sector sector : sectors) {
                statement.setString(1, sector.cycle().name());
                statement.setLong(2, sector.id().value());
                statement.executeUpdate();
            }
        }
    }

    private void updateCompanyCash(List<Company> companies) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(UPDATE_COMPANY_CASH)) {
            for (Company company : companies) {
                statement.setBigDecimal(1, company.cashPerShare());
                statement.setLong(2, company.id().value());
                statement.executeUpdate();
            }
        }
    }

    private Map<CompanyId, Long> insertReports(List<QuarterReport> reports) throws SQLException {
        Map<CompanyId, Long> ids = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(INSERT_REPORT)) {
            for (QuarterReport report : reports) {
                statement.setLong(1, report.company().value());
                statement.setInt(2, report.quarter());
                statement.setBigDecimal(3, report.expectedEps());
                statement.setBigDecimal(4, report.actualEps());
                statement.setBigDecimal(5, report.dividendPerShare());
                try (ResultSet row = statement.executeQuery()) {
                    row.next();
                    ids.put(report.company(), row.getLong(1));
                }
            }
        }
        return ids;
    }

    private void insertDividends(List<DividendPayment> dividends, Map<CompanyId, Long> reportIds) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_DIVIDEND)) {
            for (DividendPayment dividend : dividends) {
                statement.setLong(1, dividend.participant().value());
                statement.setBigDecimal(2, dividend.amount().amount());
                statement.setLong(3, reportIds.get(dividend.company()));
                statement.executeUpdate();
            }
        }
    }
}
