package bg.tues.miniex.engine;

/** Дивидентът, който един участник е получил от една компания. */
public record DividendPayment(ParticipantId participant, CompanyId company, Money amount) {
}
