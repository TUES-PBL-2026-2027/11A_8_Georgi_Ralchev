-- MiniEx: примерни данни за една малка игра.
-- Пуска се след schema.sql:
--   psql -d miniex -f database/seed.sql
--
-- Игра „Демо“ с два сектора и три компании, двама играчи и два бота.
-- Изиграна е една сделка и е обявено едно тримесечие с дивидент.

SET search_path TO miniex;

BEGIN;

INSERT INTO users (email, password_hash, display_name) VALUES
    ('admin@miniex.test', '$2a$10$placeholder.hash.for.demo.only.aaaaaaaaaaaaaaaaaaaaa', 'Учител'),
    ('ana@miniex.test',   '$2a$10$placeholder.hash.for.demo.only.bbbbbbbbbbbbbbbbbbbbb', 'Ана'),
    ('boris@miniex.test', '$2a$10$placeholder.hash.for.demo.only.ccccccccccccccccccccc', 'Борис');

INSERT INTO games (name, join_code, admin_id, status, starting_cash, current_quarter, random_seed)
VALUES ('Демо', 'DEMO01', (SELECT id FROM users WHERE email = 'admin@miniex.test'),
        'RUNNING', 10000.00, 1, 42);

INSERT INTO sectors (game_id, name, cycle, growth_expansion, growth_recession, switch_chance, fair_pe)
SELECT g.id, s.name, s.cycle::sector_cycle, s.ge, s.gr, s.sw, s.pe
FROM games g,
     (VALUES ('Технологии', 'EXPANSION', 0.0300, -0.0200, 0.150, 22.00),
             ('Енергетика', 'RECESSION', 0.0150, -0.0100, 0.100, 12.00)) AS s(name, cycle, ge, gr, sw, pe)
WHERE g.join_code = 'DEMO01';

-- Началната цена е справедливата: P/E × печалбата от тримесечия -3..0 + парите на акция преди отчета за първото.
INSERT INTO companies (game_id, sector_id, ticker, name, shares_outstanding,
                       company_growth, volatility, payout_ratio, cash_per_share, initial_price)
SELECT g.id, s.id, c.ticker, c.name, c.shares, c.growth, c.vol, c.payout, c.cps, c.price
FROM games g
JOIN (VALUES ('Технологии', 'NOVA', 'Нова Софт',      10000, 0.0100, 0.1500, 0.2000, 4.0000, 47.95),
             ('Технологии', 'PIXL', 'Пиксел Медия',   10000, 0.0050, 0.2500, 0.0000, 2.0000, 32.68),
             ('Енергетика', 'VOLT', 'Волт Енерджи',   10000, 0.0000, 0.0800, 0.6000, 6.0000, 32.21))
     AS c(sector, ticker, name, shares, growth, vol, payout, cps, price) ON true
JOIN sectors s ON s.game_id = g.id AND s.name = c.sector
WHERE g.join_code = 'DEMO01';

-- Историята преди старта (тримесечия -3..0) и първото тримесечие на играта.
INSERT INTO quarter_reports (company_id, quarter_no, expected_eps, actual_eps, dividend_per_share)
SELECT c.id, r.q, r.exp, r.act, r.div
FROM companies c
JOIN (VALUES ('NOVA', -3, 0.4800, 0.4900, 0.0980), ('NOVA', -2, 0.4950, 0.5000, 0.1000),
             ('NOVA', -1, 0.5050, 0.5100, 0.1020), ('NOVA',  0, 0.5150, 0.5200, 0.1040),
             ('NOVA',  1, 0.5350, 0.6100, 0.1220),
             ('PIXL', -3, 0.3400, 0.3300, 0.0000), ('PIXL', -2, 0.3450, 0.3500, 0.0000),
             ('PIXL', -1, 0.3500, 0.3600, 0.0000), ('PIXL',  0, 0.3650, 0.3700, 0.0000),
             ('PIXL',  1, 0.3850, 0.3400, 0.0000),
             ('VOLT', -3, 0.5500, 0.5400, 0.3240), ('VOLT', -2, 0.5400, 0.5500, 0.3300),
             ('VOLT', -1, 0.5500, 0.5500, 0.3300), ('VOLT',  0, 0.5500, 0.5600, 0.3360),
             ('VOLT',  1, 0.5500, 0.4700, 0.2820))
     AS r(ticker, q, exp, act, div) ON r.ticker = c.ticker;

-- Събитие, пуснато от администратора, и едно, избрано от модела.
INSERT INTO economic_events (game_id, target, sector_id, company_id, title, effect, start_quarter, duration_quarters, triggered_by)
SELECT g.id, 'COMPANY', NULL, c.id, 'Нов голям клиент', 0.0800, 1, 1, g.admin_id
FROM games g JOIN companies c ON c.game_id = g.id AND c.ticker = 'NOVA'
WHERE g.join_code = 'DEMO01';

INSERT INTO economic_events (game_id, target, sector_id, company_id, title, effect, start_quarter, duration_quarters, triggered_by)
SELECT g.id, 'SECTOR', s.id, NULL, 'Поевтиняване на тока', -0.0600, 1, 2, NULL
FROM games g JOIN sectors s ON s.game_id = g.id AND s.name = 'Енергетика'
WHERE g.join_code = 'DEMO01';

-- Участници: двама души с началните пари на играта и четири бота. Ботовете движат целия пазар, затова имат повече.
INSERT INTO participants (game_id, user_id, cash)
SELECT g.id, u.id, g.starting_cash
FROM games g JOIN users u ON u.email IN ('ana@miniex.test', 'boris@miniex.test')
WHERE g.join_code = 'DEMO01';

INSERT INTO participants (game_id, bot_type, bot_name, cash)
SELECT g.id, b.type::bot_type, b.name, b.cash
FROM games g,
     (VALUES ('MARKET_MAKER', 'Маркет мейкър',  450000.00),
             ('VALUE',        'Стойностен бот', 450000.00),
             ('TREND',        'Тренд бот',       60000.00),
             ('NOISE',        'Случаен бот',     60000.00)) AS b(type, name, cash)
WHERE g.join_code = 'DEMO01';

INSERT INTO ledger_entries (participant_id, amount, reason)
SELECT id, cash, 'INITIAL_DEPOSIT' FROM participants;

-- В началото всички акции са у ботовете.
INSERT INTO holdings (participant_id, company_id, game_id, quantity)
SELECT p.id, c.id, c.game_id, c.shares_outstanding * s.percent / 100
FROM participants p
JOIN (VALUES ('MARKET_MAKER', 40), ('VALUE', 50), ('TREND', 5), ('NOISE', 5)) AS s(type, percent)
     ON s.type::bot_type = p.bot_type
JOIN companies c ON c.game_id = p.game_id;

-- Една изиграна сделка: Ана купува 10 NOVA от маркет мейкъра по 48.50.
INSERT INTO orders (participant_id, company_id, game_id, side, type, limit_price, quantity, filled_quantity, status)
SELECT p.id, c.id, c.game_id, 'SELL', 'LIMIT', 48.50, 50, 10, 'PARTIALLY_FILLED'
FROM participants p JOIN companies c ON c.game_id = p.game_id AND c.ticker = 'NOVA'
WHERE p.bot_type = 'MARKET_MAKER';

INSERT INTO orders (participant_id, company_id, game_id, side, type, limit_price, quantity, filled_quantity, status)
SELECT p.id, c.id, c.game_id, 'BUY', 'LIMIT', 49.00, 10, 10, 'FILLED'
FROM participants p
JOIN users u ON u.id = p.user_id AND u.email = 'ana@miniex.test'
JOIN companies c ON c.game_id = p.game_id AND c.ticker = 'NOVA';

-- Сделката е по цената на чакащата поръчка (продажбата), не по 49.00.
INSERT INTO trades (company_id, buy_order_id, sell_order_id, price, quantity)
SELECT b.company_id, b.id, s.id, s.limit_price, 10
FROM orders b JOIN orders s ON s.company_id = b.company_id AND s.side = 'SELL'
WHERE b.side = 'BUY';

-- Пари: 485.00 за сделката и 0.1% комисиона за всяка страна (0.48, закръглена надолу).
INSERT INTO ledger_entries (participant_id, amount, reason, trade_id)
SELECT o.participant_id, x.amount, x.reason::ledger_reason, t.id
FROM trades t
JOIN orders o ON o.id IN (t.buy_order_id, t.sell_order_id)
JOIN LATERAL (VALUES
    (CASE WHEN o.id = t.buy_order_id THEN -(t.price * t.quantity) ELSE t.price * t.quantity END,
     CASE WHEN o.id = t.buy_order_id THEN 'TRADE_BUY' ELSE 'TRADE_SELL' END),
    (-trunc(t.price * t.quantity * 0.0010, 2), 'COMMISSION')
) AS x(amount, reason) ON true;

-- Акциите се преместват от продавача към купувача.
UPDATE holdings h SET quantity = h.quantity - 10
FROM participants p
WHERE p.id = h.participant_id AND p.bot_type = 'MARKET_MAKER'
  AND h.company_id = (SELECT id FROM companies WHERE ticker = 'NOVA');

INSERT INTO holdings (participant_id, company_id, game_id, quantity)
SELECT p.id, c.id, c.game_id, 10
FROM participants p
JOIN users u ON u.id = p.user_id AND u.email = 'ana@miniex.test'
JOIN companies c ON c.game_id = p.game_id AND c.ticker = 'NOVA';

-- Маркет мейкърът още продава 40 NOVA: тези акции са запазени.
UPDATE holdings h SET reserved_quantity = 40
FROM participants p
WHERE p.id = h.participant_id AND p.bot_type = 'MARKET_MAKER'
  AND h.company_id = (SELECT id FROM companies WHERE ticker = 'NOVA');

-- Борис има отворена поръчка за покупка: парите за нея са запазени.
INSERT INTO orders (participant_id, company_id, game_id, side, type, limit_price, quantity)
SELECT p.id, c.id, c.game_id, 'BUY', 'LIMIT', 30.00, 20
FROM participants p
JOIN users u ON u.id = p.user_id AND u.email = 'boris@miniex.test'
JOIN companies c ON c.game_id = p.game_id AND c.ticker = 'VOLT';

-- Дивидент за тримесечие 1 на всеки, който държи акции към момента на отчета.
INSERT INTO ledger_entries (participant_id, amount, reason, report_id)
SELECT h.participant_id, round(h.quantity * r.dividend_per_share, 2), 'DIVIDEND', r.id
FROM holdings h
JOIN quarter_reports r ON r.company_id = h.company_id AND r.quarter_no = 1
WHERE r.dividend_per_share > 0 AND h.quantity > 0;

-- Парите на всеки участник са сумата от движенията му.
UPDATE participants p
SET cash = l.total
FROM (SELECT participant_id, SUM(amount) AS total FROM ledger_entries GROUP BY participant_id) l
WHERE l.participant_id = p.id;

UPDATE participants p SET reserved_cash = 20 * 30.00 * 1.0010
FROM users u WHERE u.id = p.user_id AND u.email = 'boris@miniex.test';

COMMIT;
