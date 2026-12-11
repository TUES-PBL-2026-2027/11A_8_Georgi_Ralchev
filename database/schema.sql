-- MiniEx: схема на базата данни (PostgreSQL 16)
--
-- Пускане върху празна база:
--   psql -d miniex -f database/schema.sql
-- Файлът може да се пуска многократно: първо изтрива старата схема.

DROP SCHEMA IF EXISTS miniex CASCADE;
CREATE SCHEMA miniex;
SET search_path TO miniex;

-- ---------------------------------------------------------------------------
-- Типове с краен набор от стойности
-- ---------------------------------------------------------------------------

CREATE TYPE game_status   AS ENUM ('LOBBY', 'RUNNING', 'FINISHED');
CREATE TYPE sector_cycle  AS ENUM ('EXPANSION', 'RECESSION');
CREATE TYPE event_target  AS ENUM ('MARKET', 'SECTOR', 'COMPANY');
CREATE TYPE bot_type      AS ENUM ('MARKET_MAKER', 'VALUE', 'TREND', 'NOISE');
CREATE TYPE order_side    AS ENUM ('BUY', 'SELL');
CREATE TYPE order_type    AS ENUM ('LIMIT', 'MARKET');
CREATE TYPE order_status  AS ENUM ('OPEN', 'PARTIALLY_FILLED', 'FILLED', 'CANCELLED');
CREATE TYPE ledger_reason AS ENUM ('INITIAL_DEPOSIT', 'TRADE_BUY', 'TRADE_SELL', 'COMMISSION', 'DIVIDEND');

-- ---------------------------------------------------------------------------
-- Потребители и вход
-- ---------------------------------------------------------------------------

CREATE TABLE users (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         text        NOT NULL CHECK (email LIKE '%_@_%'),
    password_hash text        NOT NULL,
    display_name  text        NOT NULL CHECK (char_length(display_name) BETWEEN 1 AND 40),
    created_at    timestamptz NOT NULL DEFAULT now()
);
-- Един имейл е един акаунт, без значение от главни и малки букви.
CREATE UNIQUE INDEX users_email_uq ON users (lower(email));

CREATE TABLE sessions (
    token_hash char(64)    PRIMARY KEY CHECK (token_hash ~ '^[0-9a-f]{64}$'),  -- SHA-256, самият токен не се пази
    user_id    bigint      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL,
    CHECK (expires_at > created_at)
);
CREATE INDEX sessions_user_idx ON sessions (user_id);

-- ---------------------------------------------------------------------------
-- Игра и икономика
-- ---------------------------------------------------------------------------

CREATE TABLE games (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name            text          NOT NULL CHECK (char_length(name) BETWEEN 1 AND 60),
    join_code       char(6)       NOT NULL UNIQUE CHECK (join_code ~ '^[A-Z0-9]{6}$'),
    admin_id        bigint        NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    status          game_status   NOT NULL DEFAULT 'LOBBY',
    starting_cash   numeric(14,2) NOT NULL CHECK (starting_cash > 0),
    commission_rate numeric(5,4)  NOT NULL DEFAULT 0.0010 CHECK (commission_rate BETWEEN 0 AND 0.05),
    price_band      numeric(4,3)  NOT NULL DEFAULT 0.200  CHECK (price_band > 0 AND price_band < 1),
    current_quarter integer       NOT NULL DEFAULT 0 CHECK (current_quarter >= 0),
    random_seed     bigint        NOT NULL,
    created_at      timestamptz   NOT NULL DEFAULT now()
);

CREATE TABLE sectors (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game_id          bigint       NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    name             text         NOT NULL,
    cycle            sector_cycle NOT NULL DEFAULT 'EXPANSION',
    growth_expansion numeric(6,4) NOT NULL,                  -- ръст на печалбата за тримесечие при растеж
    growth_recession numeric(6,4) NOT NULL,                  -- ... и при рецесия
    switch_chance    numeric(4,3) NOT NULL CHECK (switch_chance BETWEEN 0 AND 1),  -- шанс цикълът да се смени
    fair_pe          numeric(6,2) NOT NULL CHECK (fair_pe > 0),                    -- справедлив P/E за сектора
    UNIQUE (game_id, name),
    UNIQUE (id, game_id),                                    -- цел за съставните FK по-долу
    CHECK (growth_expansion > growth_recession)
);

CREATE TABLE companies (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game_id            bigint        NOT NULL,
    sector_id          bigint        NOT NULL,
    ticker             varchar(5)    NOT NULL CHECK (ticker ~ '^[A-Z]{2,5}$'),
    name               text          NOT NULL,
    shares_outstanding bigint        NOT NULL CHECK (shares_outstanding > 0),
    company_growth     numeric(6,4)  NOT NULL,               -- собствен ръст на тримесечие
    volatility         numeric(6,4)  NOT NULL CHECK (volatility >= 0),
    payout_ratio       numeric(5,4)  NOT NULL CHECK (payout_ratio BETWEEN 0 AND 1),
    cash_per_share     numeric(14,4) NOT NULL DEFAULT 0 CHECK (cash_per_share >= 0),
    initial_price      numeric(12,2) NOT NULL CHECK (initial_price > 0),
    UNIQUE (game_id, ticker),
    UNIQUE (id, game_id),
    -- Секторът трябва да е от същата игра.
    FOREIGN KEY (sector_id, game_id) REFERENCES sectors (id, game_id) ON DELETE CASCADE
);

CREATE TABLE quarter_reports (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id         bigint        NOT NULL REFERENCES companies (id) ON DELETE CASCADE,
    quarter_no         integer       NOT NULL CHECK (quarter_no >= -3),  -- -3..0 е историята преди старта
    expected_eps       numeric(12,4) NOT NULL,
    actual_eps         numeric(12,4) NOT NULL,
    dividend_per_share numeric(12,4) NOT NULL DEFAULT 0 CHECK (dividend_per_share >= 0),
    reported_at        timestamptz   NOT NULL DEFAULT now(),
    UNIQUE (company_id, quarter_no),
    -- При загуба не се плаща дивидент.
    CHECK (actual_eps > 0 OR dividend_per_share = 0)
);

CREATE TABLE economic_events (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game_id           bigint       NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    target            event_target NOT NULL,
    sector_id         bigint,
    company_id        bigint,
    title             text         NOT NULL,
    effect            numeric(6,4) NOT NULL CHECK (effect BETWEEN -1 AND 1),  -- добавка към ръста, напр. -0.0500
    start_quarter     integer      NOT NULL CHECK (start_quarter >= 1),
    duration_quarters integer      NOT NULL DEFAULT 1 CHECK (duration_quarters >= 1),
    triggered_by      bigint       REFERENCES users (id) ON DELETE RESTRICT,  -- NULL = избрано от модела
    FOREIGN KEY (sector_id, game_id)  REFERENCES sectors (id, game_id)   ON DELETE CASCADE,
    FOREIGN KEY (company_id, game_id) REFERENCES companies (id, game_id) ON DELETE CASCADE,
    -- Целта определя кое поле е попълнено.
    CHECK (
        (target = 'MARKET'  AND sector_id IS NULL     AND company_id IS NULL) OR
        (target = 'SECTOR'  AND sector_id IS NOT NULL AND company_id IS NULL) OR
        (target = 'COMPANY' AND sector_id IS NULL     AND company_id IS NOT NULL)
    )
);
CREATE INDEX economic_events_game_idx ON economic_events (game_id, start_quarter);

-- ---------------------------------------------------------------------------
-- Участници, акции, поръчки, сделки и пари
-- ---------------------------------------------------------------------------

CREATE TABLE participants (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game_id       bigint        NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    user_id       bigint        REFERENCES users (id) ON DELETE RESTRICT,
    bot_type      bot_type,
    bot_name      text,
    cash          numeric(14,2) NOT NULL CHECK (cash >= 0),
    reserved_cash numeric(14,2) NOT NULL DEFAULT 0 CHECK (reserved_cash >= 0),
    joined_at     timestamptz   NOT NULL DEFAULT now(),
    UNIQUE (game_id, user_id),                               -- човек влиза в игра само веднъж
    UNIQUE (id, game_id),
    CHECK (reserved_cash <= cash),
    -- Точно едно от двете: или човек, или бот с име.
    CHECK (
        (user_id IS NOT NULL AND bot_type IS NULL     AND bot_name IS NULL) OR
        (user_id IS NULL     AND bot_type IS NOT NULL AND bot_name IS NOT NULL)
    )
);

CREATE TABLE holdings (
    participant_id    bigint NOT NULL,
    company_id        bigint NOT NULL,
    game_id           bigint NOT NULL,
    quantity          bigint NOT NULL CHECK (quantity >= 0),
    reserved_quantity bigint NOT NULL DEFAULT 0 CHECK (reserved_quantity >= 0),
    PRIMARY KEY (participant_id, company_id),
    CHECK (reserved_quantity <= quantity),
    -- Участникът и компанията трябва да са от една и съща игра.
    FOREIGN KEY (participant_id, game_id) REFERENCES participants (id, game_id) ON DELETE CASCADE,
    FOREIGN KEY (company_id, game_id)     REFERENCES companies (id, game_id)    ON DELETE CASCADE
);

CREATE TABLE orders (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,  -- редът на id е редът на пристигане
    participant_id  bigint        NOT NULL,
    company_id      bigint        NOT NULL,
    game_id         bigint        NOT NULL,
    side            order_side    NOT NULL,
    type            order_type    NOT NULL,
    limit_price     numeric(12,2) CHECK (limit_price > 0),
    quantity        bigint        NOT NULL CHECK (quantity > 0),
    filled_quantity bigint        NOT NULL DEFAULT 0,
    status          order_status  NOT NULL DEFAULT 'OPEN',
    created_at      timestamptz   NOT NULL DEFAULT now(),
    UNIQUE (id, company_id),
    FOREIGN KEY (participant_id, game_id) REFERENCES participants (id, game_id) ON DELETE RESTRICT,
    FOREIGN KEY (company_id, game_id)     REFERENCES companies (id, game_id)    ON DELETE RESTRICT,
    -- Лимитна цена има точно при limit поръчка.
    CHECK ((type = 'LIMIT') = (limit_price IS NOT NULL)),
    CHECK (filled_quantity BETWEEN 0 AND quantity),
    -- Статусът отговаря на изпълненото количество.
    CHECK (
        (status = 'OPEN'             AND filled_quantity = 0) OR
        (status = 'PARTIALLY_FILLED' AND filled_quantity > 0 AND filled_quantity < quantity) OR
        (status = 'FILLED'           AND filled_quantity = quantity) OR
        (status = 'CANCELLED'        AND filled_quantity < quantity)
    )
);
-- Книгата с поръчки се възстановява само от отворените поръчки.
CREATE INDEX orders_open_book_idx ON orders (company_id, side, limit_price, id)
    WHERE status IN ('OPEN', 'PARTIALLY_FILLED');
CREATE INDEX orders_participant_idx ON orders (participant_id, created_at DESC);

CREATE TABLE trades (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id    bigint        NOT NULL,
    buy_order_id  bigint        NOT NULL,
    sell_order_id bigint        NOT NULL,
    price         numeric(12,2) NOT NULL CHECK (price > 0),
    quantity      bigint        NOT NULL CHECK (quantity > 0),
    executed_at   timestamptz   NOT NULL DEFAULT now(),
    -- И двете поръчки трябва да са за същата компания.
    FOREIGN KEY (buy_order_id, company_id)  REFERENCES orders (id, company_id) ON DELETE RESTRICT,
    FOREIGN KEY (sell_order_id, company_id) REFERENCES orders (id, company_id) ON DELETE RESTRICT,
    CHECK (buy_order_id <> sell_order_id)
);
CREATE INDEX trades_company_time_idx ON trades (company_id, executed_at);
CREATE INDEX trades_buy_idx  ON trades (buy_order_id);
CREATE INDEX trades_sell_idx ON trades (sell_order_id);

CREATE TABLE ledger_entries (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    participant_id bigint        NOT NULL REFERENCES participants (id) ON DELETE CASCADE,
    amount         numeric(14,2) NOT NULL CHECK (amount <> 0),
    reason         ledger_reason NOT NULL,
    trade_id       bigint        REFERENCES trades (id) ON DELETE RESTRICT,
    report_id      bigint        REFERENCES quarter_reports (id) ON DELETE NO ACTION,
    created_at     timestamptz   NOT NULL DEFAULT now(),
    -- Всяко движение има основание, а знакът отговаря на причината.
    CHECK (
        (reason = 'INITIAL_DEPOSIT' AND amount > 0 AND trade_id IS NULL     AND report_id IS NULL) OR
        (reason = 'TRADE_BUY'       AND amount < 0 AND trade_id IS NOT NULL AND report_id IS NULL) OR
        (reason = 'TRADE_SELL'      AND amount > 0 AND trade_id IS NOT NULL AND report_id IS NULL) OR
        (reason = 'COMMISSION'      AND amount < 0 AND trade_id IS NOT NULL AND report_id IS NULL) OR
        (reason = 'DIVIDEND'        AND amount > 0 AND trade_id IS NULL     AND report_id IS NOT NULL)
    )
);
CREATE INDEX ledger_participant_idx ON ledger_entries (participant_id);
CREATE INDEX ledger_trade_idx  ON ledger_entries (trade_id)  WHERE trade_id IS NOT NULL;
CREATE INDEX ledger_report_idx ON ledger_entries (report_id) WHERE report_id IS NOT NULL;

-- ---------------------------------------------------------------------------
-- Изгледи
-- ---------------------------------------------------------------------------

-- Последна цена на всяка компания: последната сделка, а без сделки началната цена.
CREATE VIEW v_last_price AS
SELECT c.id AS company_id,
       c.game_id,
       c.ticker,
       COALESCE(t.price, c.initial_price) AS price
FROM companies c
LEFT JOIN LATERAL (
    SELECT price FROM trades
    WHERE company_id = c.id
    ORDER BY executed_at DESC, id DESC
    LIMIT 1
) t ON true;

-- Класация: пари плюс акции по последна цена, с място в рамките на играта.
CREATE VIEW v_leaderboard AS
WITH worth AS (
    SELECT p.id AS participant_id,
           p.game_id,
           COALESCE(u.display_name, p.bot_name) AS name,
           p.user_id IS NULL AS is_bot,
           p.cash + COALESCE(SUM(h.quantity * lp.price), 0) AS net_worth
    FROM participants p
    LEFT JOIN users u         ON u.id = p.user_id
    LEFT JOIN holdings h      ON h.participant_id = p.id
    LEFT JOIN v_last_price lp ON lp.company_id = h.company_id
    GROUP BY p.id, p.game_id, u.display_name, p.bot_name, p.user_id, p.cash
)
SELECT game_id,
       RANK() OVER (PARTITION BY game_id ORDER BY net_worth DESC) AS place,
       name,
       is_bot,
       net_worth
FROM worth;
