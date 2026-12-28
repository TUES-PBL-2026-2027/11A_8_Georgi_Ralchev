package bg.tues.miniex.web;

import bg.tues.miniex.application.AuthService;
import bg.tues.miniex.application.GameId;
import bg.tues.miniex.application.GameInfo;
import bg.tues.miniex.application.GameService;
import bg.tues.miniex.application.MarketQueries;
import bg.tues.miniex.application.OrderResult;
import bg.tues.miniex.application.Portfolio;
import bg.tues.miniex.application.Position;
import bg.tues.miniex.application.User;
import bg.tues.miniex.economy.QuarterReport;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.OrderStatus;
import bg.tues.miniex.engine.Trade;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.Cookie;
import io.javalin.http.HttpStatus;
import io.javalin.http.SameSite;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** HTTP пътищата: превръща заявката в извикване на приложението и резултата в JSON. Правила тук няма. */
final class Api {

    private static final String SESSION = "session";
    private static final String USER = "user";

    private final AuthService auth;
    private final GameService games;
    private final MarketQueries market;
    private final ObjectMapper json;
    private final boolean secureCookie;

    Api(AuthService auth, GameService games, MarketQueries market, ObjectMapper json, boolean secureCookie) {
        this.auth = auth;
        this.games = games;
        this.market = market;
        this.json = json;
        this.secureCookie = secureCookie;
    }

    void addTo(RoutesConfig routes) {
        routes.get("/health", ctx -> ctx.result("ok"));

        routes.post("/api/auth/register", this::register);
        routes.post("/api/auth/login", this::login);
        routes.post("/api/auth/logout", this::logout);

        // Всичко за игрите е само за влезли потребители. Проверката е на едно място, за да не се забрави никъде.
        routes.before("/api/games", this::requireLogin);
        routes.before("/api/games/*", this::requireLogin);
        routes.get("/api/games", ctx -> ctx.json(games.gamesOf(user(ctx).id())));
        routes.post("/api/games", this::createGame);
        routes.post("/api/games/join", this::joinGame);

        routes.get("/api/games/{id}/companies", ctx -> ctx.json(market.companies(visibleGame(ctx))));
        routes.get("/api/games/{id}/companies/{company}", this::company);
        routes.get("/api/games/{id}/companies/{company}/book",
                ctx -> ctx.json(market.book(visibleGame(ctx), companyId(ctx))));
        routes.get("/api/games/{id}/companies/{company}/candles", this::candles);

        routes.post("/api/games/{id}/orders", this::placeOrder);
        routes.delete("/api/games/{id}/orders/{order}", this::cancelOrder);
        routes.get("/api/games/{id}/orders", ctx -> ctx.json(market.orders(
                games.participant(user(ctx).id(), gameId(ctx)), "open".equals(ctx.queryParam("status")))));
        routes.get("/api/games/{id}/portfolio", ctx -> ctx.json(PortfolioView.of(
                market.portfolio(games.participant(user(ctx).id(), gameId(ctx))))));
        routes.get("/api/games/{id}/leaderboard", ctx -> ctx.json(market.leaderboard(visibleGame(ctx))));

        routes.post("/api/games/{id}/quarters/next", this::nextQuarter);
        routes.post("/api/games/{id}/events", this::triggerEvent);
        routes.post("/api/games/{id}/finish", this::finishGame);
    }

    private void register(Context ctx) throws JsonProcessingException {
        Requests.Register request = body(ctx, Requests.Register.class);
        User user = auth.register(request.email(), request.password(), request.displayName());
        startSession(ctx, auth.login(user.email(), request.password()));
        ctx.status(HttpStatus.CREATED).json(user);
    }

    private void login(Context ctx) throws JsonProcessingException {
        Requests.Login request = body(ctx, Requests.Login.class);
        AuthService.Login login = auth.login(request.email(), request.password());
        startSession(ctx, login);
        ctx.json(login.user());
    }

    private void logout(Context ctx) {
        String token = ctx.cookie(SESSION);
        if (token != null) {
            auth.logout(token);
        }
        ctx.removeCookie(SESSION, "/");
        ctx.status(HttpStatus.NO_CONTENT);
    }

    /** HttpOnly: JavaScript не вижда токена. SameSite=Strict: чужд сайт не може да праща заявки от името на играча. */
    private void startSession(Context ctx, AuthService.Login login) {
        Cookie cookie = new Cookie(SESSION, login.token());
        cookie.setPath("/");
        cookie.setMaxAge((int) login.validFor().toSeconds());
        cookie.setHttpOnly(true);
        cookie.setSecure(secureCookie);
        cookie.setSameSite(SameSite.STRICT);
        ctx.cookie(cookie);
    }

    private void requireLogin(Context ctx) {
        String token = ctx.cookie(SESSION);
        User user = token == null ? null : auth.userOf(token).orElse(null);
        if (user == null) {
            throw new NotLoggedInException();
        }
        ctx.attribute(USER, user);
    }

    private void createGame(Context ctx) throws JsonProcessingException {
        GameInfo game = games.create(body(ctx, Requests.CreateGame.class).by(user(ctx).id()));
        ctx.status(HttpStatus.CREATED).json(game);
    }

    private void joinGame(Context ctx) throws JsonProcessingException {
        ctx.json(games.join(user(ctx).id(), body(ctx, Requests.JoinGame.class).code()));
    }

    private void company(Context ctx) {
        GameId game = visibleGame(ctx);
        CompanyId id = companyId(ctx);
        MarketQueries.CompanyQuote quote = market.companies(game).stream()
                .filter(company -> company.id().equals(id)).findFirst()
                .orElseThrow(NotFoundException::new);
        ctx.json(new CompanyProfile(quote, market.reports(game, id)));
    }

    private void candles(Context ctx) {
        int minutes = ctx.queryParam("minutes") == null ? 1 : (int) number(ctx.queryParam("minutes"));
        if (minutes < 1 || minutes > 1440) {
            throw new IllegalArgumentException("minutes must be between 1 and 1440");
        }
        ctx.json(market.candles(visibleGame(ctx), companyId(ctx), minutes));
    }

    private void placeOrder(Context ctx) throws JsonProcessingException {
        OrderResult result = games.placeOrder(user(ctx).id(), gameId(ctx),
                body(ctx, Requests.PlaceOrder.class).toOrder());
        ctx.status(HttpStatus.CREATED).json(OrderView.of(result));
    }

    private void cancelOrder(Context ctx) {
        OrderId order = new OrderId(number(ctx.pathParam("order")));
        ctx.json(OrderView.of(games.cancelOrder(user(ctx).id(), gameId(ctx), order)));
    }

    private void nextQuarter(Context ctx) {
        var quarter = games.nextQuarter(user(ctx).id(), gameId(ctx)).quarter();
        ctx.json(new QuarterView(quarter.number(), quarter.reports().stream().map(ReportView::of).toList()));
    }

    private void triggerEvent(Context ctx) throws JsonProcessingException {
        Requests.TriggerEvent request = body(ctx, Requests.TriggerEvent.class);
        var result = games.triggerEvent(user(ctx).id(), gameId(ctx), request.title(), request.eventTarget(),
                request.effect(), request.duration());
        ctx.status(HttpStatus.CREATED)
                .json(Map.of("title", result.title(), "startQuarter", result.event().startQuarter()));
    }

    /** Отговорът е крайното класиране. */
    private void finishGame(Context ctx) {
        games.finish(user(ctx).id(), gameId(ctx));
        ctx.json(market.leaderboard(gameId(ctx)));
    }

    private <T> T body(Context ctx, Class<T> type) throws JsonProcessingException {
        T body = json.readValue(ctx.body(), type);
        if (body == null) {
            throw new IllegalArgumentException("the body must be a JSON object");
        }
        return body;
    }

    private static User user(Context ctx) {
        return ctx.attribute(USER);
    }

    /** Играта от адреса, но само ако потребителят има право да я гледа. */
    private GameId visibleGame(Context ctx) {
        return games.requireAccess(user(ctx).id(), gameId(ctx)).id();
    }

    private static GameId gameId(Context ctx) {
        return new GameId(number(ctx.pathParam("id")));
    }

    private static CompanyId companyId(Context ctx) {
        return new CompanyId(number(ctx.pathParam("company")));
    }

    private static long number(String text) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("not a number: " + text);
        }
    }

    record CompanyProfile(MarketQueries.CompanyQuote company, List<MarketQueries.Report> reports) {
    }

    record OrderView(OrderId id, OrderStatus status, long filled, long remaining, List<TradeView> trades) {

        static OrderView of(OrderResult result) {
            return new OrderView(result.order().id(), result.order().status(), result.order().filled(),
                    result.order().remaining(), result.trades().stream().map(TradeView::of).toList());
        }
    }

    record TradeView(Money price, long quantity) {

        static TradeView of(Trade trade) {
            return new TradeView(trade.price(), trade.quantity());
        }
    }

    record QuarterView(int quarter, List<ReportView> reports) {
    }

    record ReportView(CompanyId company, BigDecimal expectedEps, BigDecimal actualEps, BigDecimal surprise,
                      BigDecimal dividendPerShare) {

        static ReportView of(QuarterReport report) {
            return new ReportView(report.company(), report.expectedEps(), report.actualEps(), report.surprise(),
                    report.dividendPerShare());
        }
    }

    record PortfolioView(Money startingCash, Money cash, Money reservedCash, Money netWorth, Money profit,
                         List<PositionView> positions) {

        static PortfolioView of(Portfolio portfolio) {
            return new PortfolioView(portfolio.startingCash(), portfolio.cash(), portfolio.reservedCash(),
                    portfolio.netWorth(), portfolio.profit(),
                    portfolio.positions().stream().map(PositionView::of).toList());
        }
    }

    record PositionView(CompanyId company, String ticker, long quantity, Money averagePrice, Money lastPrice,
                        Money value, Money profit) {

        static PositionView of(Position position) {
            return new PositionView(position.company(), position.ticker(), position.quantity(),
                    position.averagePrice(), position.lastPrice(), position.value(), position.profit());
        }
    }

    /** Няма валидна сесия. */
    static final class NotLoggedInException extends RuntimeException {
    }

    static final class NotFoundException extends RuntimeException {
    }
}
