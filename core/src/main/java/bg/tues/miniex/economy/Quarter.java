package bg.tues.miniex.economy;

import java.util.List;

/** Всичко, което едно ново тримесечие е променило в икономиката. */
public record Quarter(int number, List<Sector> sectors, List<Company> companies, List<QuarterReport> reports) {

    public Quarter {
        sectors = List.copyOf(sectors);
        companies = List.copyOf(companies);
        reports = List.copyOf(reports);
    }
}
