package bg.tues.miniex.economy;

import bg.tues.miniex.engine.CompanyId;

/** Кого засяга едно икономическо събитие. */
public sealed interface EventTarget {

    boolean includes(Company company);

    record WholeMarket() implements EventTarget {

        @Override
        public boolean includes(Company company) {
            return true;
        }
    }

    record OneSector(SectorId sector) implements EventTarget {

        @Override
        public boolean includes(Company company) {
            return company.sector().equals(sector);
        }
    }

    record OneCompany(CompanyId id) implements EventTarget {

        @Override
        public boolean includes(Company company) {
            return company.id().equals(id);
        }
    }
}
