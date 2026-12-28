package bg.tues.miniex.application;

import bg.tues.miniex.engine.OrderId;

/** Раздава номера на поръчките. Всеки следващ номер е по-голям, защото по него се познава кой е бил пръв. */
@FunctionalInterface
public interface OrderIds {

    OrderId next();
}
