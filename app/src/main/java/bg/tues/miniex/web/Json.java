package bg.tues.miniex.web;

import bg.tues.miniex.application.GameId;
import bg.tues.miniex.application.UserId;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderId;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.io.IOException;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Function;

/** Как изглеждат нашите типове в JSON: парите са число с два знака, а номерата са просто числа. */
final class Json {

    private Json() {
    }

    static ObjectMapper mapper() {
        SimpleModule types = new SimpleModule()
                .addSerializer(Instant.class, ToStringSerializer.instance)
                .addSerializer(Money.class, as(Money::amount))
                .addSerializer(GameId.class, as(GameId::value))
                .addSerializer(UserId.class, as(UserId::value))
                .addSerializer(CompanyId.class, as(CompanyId::value))
                .addSerializer(OrderId.class, as(OrderId::value))
                .addSerializer(Optional.class, as(optional -> optional.orElse(null)));
        return JsonMapper.builder()
                .addModule(types)
                // Пропуснато или сбъркано поле е грешка на клиента, а не тиха нула.
                .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                .build();
    }

    private static <T> JsonSerializer<T> as(Function<T, Object> value) {
        return new JsonSerializer<>() {
            @Override
            public void serialize(T object, JsonGenerator json, SerializerProvider provider) throws IOException {
                provider.defaultSerializeValue(value.apply(object), json);
            }
        };
    }
}
