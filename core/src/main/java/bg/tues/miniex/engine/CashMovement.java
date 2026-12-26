package bg.tues.miniex.engine;

/** Едно движение на пари по сметка: с плюс, ако влизат, и с минус, ако излизат. */
public record CashMovement(ParticipantId participant, Money amount, LedgerReason reason, Trade trade) {
}
