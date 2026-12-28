package bg.tues.miniex.web;

import bg.tues.miniex.application.Refusal;
import bg.tues.miniex.application.RefusedException;
import bg.tues.miniex.engine.OrderRejectedException;
import bg.tues.miniex.engine.RejectReason;
import com.fasterxml.jackson.core.JsonProcessingException;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;

/** Превръща грешките в HTTP статус и кратък JSON. Вътрешните подробности остават само в лога. */
final class Errors {

    private static final Logger LOG = System.getLogger(Errors.class.getName());

    private Errors() {
    }

    static void addTo(RoutesConfig routes) {
        routes.exception(Api.NotLoggedInException.class,
                (e, ctx) -> answer(ctx, HttpStatus.UNAUTHORIZED, "NOT_LOGGED_IN", "log in first"));
        routes.exception(Api.NotFoundException.class,
                (e, ctx) -> answer(ctx, HttpStatus.NOT_FOUND, "NOT_FOUND", "no such thing"));
        routes.exception(RefusedException.class,
                (e, ctx) -> answer(ctx, statusOf(e.reason()), e.reason().name(), e.getMessage()));
        routes.exception(OrderRejectedException.class,
                (e, ctx) -> answer(ctx, statusOf(e.reason()), e.reason().name(), e.getMessage()));
        routes.exception(JsonProcessingException.class,
                (e, ctx) -> answer(ctx, HttpStatus.BAD_REQUEST, "INVALID_INPUT", e.getOriginalMessage()));
        routes.exception(IllegalArgumentException.class,
                (e, ctx) -> answer(ctx, HttpStatus.BAD_REQUEST, "INVALID_INPUT", e.getMessage()));
        routes.exception(Exception.class, (e, ctx) -> {
            LOG.log(Level.ERROR, ctx.method() + " " + ctx.path() + " failed", e);
            answer(ctx, HttpStatus.INTERNAL_SERVER_ERROR, "SERVER_ERROR", "something went wrong");
        });
    }

    private static HttpStatus statusOf(Refusal reason) {
        return switch (reason) {
            case WRONG_EMAIL_OR_PASSWORD -> HttpStatus.UNAUTHORIZED;
            case NOT_IN_THIS_GAME, NOT_THE_ADMIN -> HttpStatus.FORBIDDEN;
            case UNKNOWN_GAME, UNKNOWN_EVENT_TARGET -> HttpStatus.NOT_FOUND;
            case EMAIL_TAKEN, GAME_FINISHED -> HttpStatus.CONFLICT;
        };
    }

    /** 422: заявката е написана правилно, но борсата не я приема. */
    private static HttpStatus statusOf(RejectReason reason) {
        return reason == RejectReason.UNKNOWN_COMPANY || reason == RejectReason.UNKNOWN_ORDER
                ? HttpStatus.NOT_FOUND : HttpStatus.UNPROCESSABLE_CONTENT;
    }

    private static void answer(Context ctx, HttpStatus status, String error, String message) {
        ctx.status(status).json(new Body(error, message));
    }

    record Body(String error, String message) {
    }
}
