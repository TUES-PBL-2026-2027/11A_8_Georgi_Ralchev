package bg.tues.miniex.application;

/** Вика се от нишката на играта, затова трябва да приключва бързо. */
@FunctionalInterface
public interface MarketEventListener {

    void onEvent(MarketEvent event);
}
