package bg.tues.miniex.application;

import bg.tues.miniex.bot.Bot;
import bg.tues.miniex.bot.MarketView;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.OrderRejectedException;
import bg.tues.miniex.engine.OrderRequest;
import java.util.ArrayList;
import java.util.List;

/** Един ход на всички ботове: всеки маха старите си оферти, поглежда пазара и пуска нови. */
public record BotRoundCommand() implements GameCommand<BotRoundResult> {

    @Override
    public BotRoundResult execute(GameState state) {
        List<CompanyId> companies = state.economy().companyIds();
        companies.forEach(company -> state.prices().add(company, state.exchange().lastPrice(company)));

        List<OrderResult> withdrawn = new ArrayList<>();
        List<OrderResult> placed = new ArrayList<>();
        for (Bot bot : state.bots()) {
            state.exchange().waitingOrders(bot.id()).forEach(order ->
                    withdrawn.add(new CancelOrderCommand(bot.id(), order.id()).execute(state)));
            for (CompanyId company : companies) {
                decide(bot, company, state).forEach(request -> place(bot, request, state, placed));
            }
        }
        return new BotRoundResult(withdrawn, placed);
    }

    private static List<OrderRequest> decide(Bot bot, CompanyId company, GameState state) {
        Exchange exchange = state.exchange();
        return bot.strategy().decide(new MarketView(exchange, bot.id(), company,
                state.economy().fairPrice(company), state.prices().of(company)));
    }

    private static void place(Bot bot, OrderRequest request, GameState state, List<OrderResult> placed) {
        try {
            placed.add(new PlaceOrderCommand(bot.id(), request).execute(state));
        } catch (OrderRejectedException e) {
            // Първата поръчка на бота може да премести цената така, че втората вече да е извън коридора.
            // Отказаната поръчка не оставя следи, затова ботът просто опитва пак на следващия ход.
        }
    }
}
