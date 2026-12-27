package bg.tues.miniex.economy;

/** Състоянието на един сектор. Имената съвпадат със sector_cycle в базата. */
public enum SectorCycle {
    EXPANSION,
    RECESSION;

    public SectorCycle opposite() {
        return this == EXPANSION ? RECESSION : EXPANSION;
    }
}
