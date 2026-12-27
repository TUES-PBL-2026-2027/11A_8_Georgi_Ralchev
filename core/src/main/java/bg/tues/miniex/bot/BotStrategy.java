package bg.tues.miniex.bot;

import bg.tues.miniex.engine.OrderRequest;
import java.util.List;

/** Как един вид бот решава какво да търгува. Ботът само решава, а поръчките му минават през борсата като всички други. */
public interface BotStrategy {

    /**
     * Поръчките, които ботът иска да пусне сега. Празен списък значи, че чака. Старите му чакащи поръчки се отменят
     * преди всяко решение, затова тук той има на разположение всичките си пари и акции.
     */
    List<OrderRequest> decide(MarketView market);
}
