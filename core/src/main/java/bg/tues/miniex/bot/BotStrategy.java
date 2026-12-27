package bg.tues.miniex.bot;

import bg.tues.miniex.engine.OrderRequest;
import java.util.List;

/** Как един вид бот решава какво да търгува. Ботът само решава, а поръчките му минават през борсата като всички други. */
public interface BotStrategy {

    /** Поръчките, които ботът иска да пусне сега. Празен списък значи, че чака. */
    List<OrderRequest> decide(MarketView market);
}
