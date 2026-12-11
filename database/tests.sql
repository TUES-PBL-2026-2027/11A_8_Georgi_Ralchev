-- MiniEx: проверки на схемата.
-- Пуска се след schema.sql и seed.sql:
--   psql -d miniex -v ON_ERROR_STOP=1 -f database/tests.sql
--
-- Част 1 проверява, че базата отказва невъзможни данни.
-- Част 2 проверява, че примерните данни спазват правилата на борсата.
-- При провал скриптът спира с грешка. При успех всяка проверка печата PASS.

SET search_path TO miniex;

-- Изпълнява заявка, която трябва да бъде отказана, и проверява кода на грешката.
CREATE OR REPLACE FUNCTION pg_temp.expect_error(label text, stmt text, expected_state text)
RETURNS void LANGUAGE plpgsql AS $$
BEGIN
    BEGIN
        EXECUTE stmt;
    EXCEPTION WHEN OTHERS THEN
        IF SQLSTATE = expected_state THEN
            RAISE NOTICE 'PASS  %', label;
            RETURN;
        END IF;
        RAISE EXCEPTION 'FAIL  % (очаквах %, получих %: %)', label, expected_state, SQLSTATE, SQLERRM;
    END;
    RAISE EXCEPTION 'FAIL  % (заявката мина, а трябваше да бъде отказана)', label;
END $$;

CREATE OR REPLACE FUNCTION pg_temp.expect_true(label text, ok boolean)
RETURNS void LANGUAGE plpgsql AS $$
BEGIN
    IF ok THEN
        RAISE NOTICE 'PASS  %', label;
    ELSE
        RAISE EXCEPTION 'FAIL  %', label;
    END IF;
END $$;

-- 23514 = CHECK, 23503 = FOREIGN KEY, 23505 = UNIQUE, 23502 = NOT NULL

-- ---------------------------------------------------------------------------
-- Част 1: отказани данни
-- ---------------------------------------------------------------------------

SELECT pg_temp.expect_error('парите не стават отрицателни',
    $$UPDATE participants SET cash = -1 WHERE id = (SELECT min(id) FROM participants)$$, '23514');

SELECT pg_temp.expect_error('не се запазват повече пари, отколкото има',
    $$UPDATE participants SET reserved_cash = cash + 1 WHERE id = (SELECT min(id) FROM participants)$$, '23514');

SELECT pg_temp.expect_error('участникът е или човек, или бот, не и двете',
    $$INSERT INTO participants (game_id, user_id, bot_type, bot_name, cash)
      SELECT g.id, u.id, 'NOISE', 'X', 100 FROM games g, users u
      WHERE u.email = 'admin@miniex.test' LIMIT 1$$, '23514');

SELECT pg_temp.expect_error('човек влиза в една игра само веднъж',
    $$INSERT INTO participants (game_id, user_id, cash)
      SELECT p.game_id, p.user_id, 100 FROM participants p WHERE p.user_id IS NOT NULL LIMIT 1$$, '23505');

SELECT pg_temp.expect_error('market поръчка няма лимитна цена',
    $$INSERT INTO orders (participant_id, company_id, game_id, side, type, limit_price, quantity)
      SELECT p.id, c.id, c.game_id, 'BUY', 'MARKET', 10.00, 1
      FROM participants p JOIN companies c ON c.game_id = p.game_id LIMIT 1$$, '23514');

SELECT pg_temp.expect_error('limit поръчка има лимитна цена',
    $$INSERT INTO orders (participant_id, company_id, game_id, side, type, quantity)
      SELECT p.id, c.id, c.game_id, 'BUY', 'LIMIT', 1
      FROM participants p JOIN companies c ON c.game_id = p.game_id LIMIT 1$$, '23514');

SELECT pg_temp.expect_error('не се изпълнява повече от поръчаното',
    $$UPDATE orders SET filled_quantity = quantity + 1 WHERE id = (SELECT min(id) FROM orders)$$, '23514');

SELECT pg_temp.expect_error('статус FILLED изисква изпълнено цялото количество',
    $$UPDATE orders SET status = 'FILLED' WHERE status = 'OPEN'$$, '23514');

SELECT pg_temp.expect_error('не се притежават отрицателен брой акции',
    $$UPDATE holdings SET quantity = -5 WHERE participant_id = (SELECT min(participant_id) FROM holdings)$$, '23514');

SELECT pg_temp.expect_error('акциите в продажба не са повече от притежаваните',
    $$UPDATE holdings SET reserved_quantity = quantity + 1 WHERE participant_id = (SELECT min(participant_id) FROM holdings)$$, '23514');

SELECT pg_temp.expect_error('покупка в ledger е отрицателна сума',
    $$INSERT INTO ledger_entries (participant_id, amount, reason, trade_id)
      SELECT (SELECT min(id) FROM participants), 100, 'TRADE_BUY', (SELECT min(id) FROM trades)$$, '23514');

SELECT pg_temp.expect_error('дивидентът сочи към отчет',
    $$INSERT INTO ledger_entries (participant_id, amount, reason)
      SELECT min(id), 5, 'DIVIDEND' FROM participants$$, '23514');

SELECT pg_temp.expect_error('при загуба няма дивидент',
    $$INSERT INTO quarter_reports (company_id, quarter_no, expected_eps, actual_eps, dividend_per_share)
      SELECT min(id), 99, 0.10, -0.05, 0.02 FROM companies$$, '23514');

SELECT pg_temp.expect_error('тикерът е уникален в рамките на играта',
    $$INSERT INTO companies (game_id, sector_id, ticker, name, shares_outstanding, company_growth, volatility, payout_ratio, initial_price)
      SELECT c.game_id, c.sector_id, c.ticker, 'Копие', 100, 0, 0, 0, 1 FROM companies c LIMIT 1$$, '23505');

SELECT pg_temp.expect_error('имейлът е уникален без значение от главните букви',
    $$INSERT INTO users (email, password_hash, display_name) VALUES ('ANA@miniex.test', 'x', 'Ана 2')$$, '23505');

-- За следващите проверки е нужна втора игра.
INSERT INTO games (name, join_code, admin_id, starting_cash, random_seed)
SELECT 'Друга игра', 'OTHER1', id, 5000, 7 FROM users WHERE email = 'admin@miniex.test';
INSERT INTO sectors (game_id, name, growth_expansion, growth_recession, switch_chance, fair_pe)
SELECT id, 'Банки', 0.01, -0.01, 0.1, 10 FROM games WHERE join_code = 'OTHER1';

SELECT pg_temp.expect_error('компания не може да е в сектор от друга игра',
    $$INSERT INTO companies (game_id, sector_id, ticker, name, shares_outstanding, company_growth, volatility, payout_ratio, initial_price)
      SELECT g.id, s.id, 'ZZZ', 'Чужда', 100, 0, 0, 0, 1
      FROM games g, sectors s
      WHERE g.join_code = 'DEMO01' AND s.name = 'Банки'$$, '23503');

SELECT pg_temp.expect_error('участник не може да търгува компания от друга игра',
    $$INSERT INTO orders (participant_id, company_id, game_id, side, type, limit_price, quantity)
      SELECT p.id, c.id, g2.id, 'BUY', 'LIMIT', 10, 1
      FROM participants p, companies c, games g2
      WHERE g2.join_code = 'OTHER1' LIMIT 1$$, '23503');

SELECT pg_temp.expect_error('сделка свързва поръчки само за една и съща компания',
    $$INSERT INTO trades (company_id, buy_order_id, sell_order_id, price, quantity)
      SELECT (SELECT id FROM companies WHERE ticker = 'PIXL'), b.id, s.id, 10, 1
      FROM orders b, orders s WHERE b.side = 'BUY' AND s.side = 'SELL' LIMIT 1$$, '23503');

SELECT pg_temp.expect_error('игра с поръчки не може да се изтрие',
    $$DELETE FROM games WHERE join_code = 'DEMO01'$$, '23503');

SELECT pg_temp.expect_error('потребител, който администрира игра, не може да се изтрие',
    $$DELETE FROM users WHERE email = 'admin@miniex.test'$$, '23503');

-- Игра без история се трие изцяло: сектори, компании и участници отиват с нея.
DELETE FROM games WHERE join_code = 'OTHER1';
SELECT pg_temp.expect_true('игра без поръчки се изтрива заедно със секторите си',
    NOT EXISTS (SELECT 1 FROM sectors WHERE name = 'Банки'));

-- ---------------------------------------------------------------------------
-- Част 2: правилата на борсата върху примерните данни
-- ---------------------------------------------------------------------------

SELECT pg_temp.expect_true('парите на всеки участник = сумата от движенията му в ledger',
    NOT EXISTS (
        SELECT 1 FROM participants p
        LEFT JOIN (SELECT participant_id, SUM(amount) AS total FROM ledger_entries GROUP BY participant_id) l
               ON l.participant_id = p.id
        WHERE p.cash <> COALESCE(l.total, 0)));

SELECT pg_temp.expect_true('акциите на всяка компания = емитираните акции',
    NOT EXISTS (
        SELECT 1 FROM companies c
        LEFT JOIN (SELECT company_id, SUM(quantity) AS total FROM holdings GROUP BY company_id) h
               ON h.company_id = c.id
        WHERE COALESCE(h.total, 0) <> c.shares_outstanding));

SELECT pg_temp.expect_true('изпълненото по поръчка = сумата от сделките ѝ',
    NOT EXISTS (
        SELECT 1 FROM orders o
        WHERE o.filled_quantity <> (SELECT COALESCE(SUM(t.quantity), 0) FROM trades t
                                    WHERE o.id IN (t.buy_order_id, t.sell_order_id))));

SELECT pg_temp.expect_true('сделката е между участници от една игра',
    NOT EXISTS (
        SELECT 1 FROM trades t
        JOIN orders b ON b.id = t.buy_order_id
        JOIN orders s ON s.id = t.sell_order_id
        WHERE b.game_id <> s.game_id OR b.side <> 'BUY' OR s.side <> 'SELL'));

SELECT pg_temp.expect_true('сделката е в рамките на лимитите на двете поръчки',
    NOT EXISTS (
        SELECT 1 FROM trades t
        JOIN orders b ON b.id = t.buy_order_id
        JOIN orders s ON s.id = t.sell_order_id
        WHERE (b.type = 'LIMIT' AND t.price > b.limit_price)
           OR (s.type = 'LIMIT' AND t.price < s.limit_price)));

SELECT pg_temp.expect_true('класацията подрежда всички участници в играта',
    (SELECT count(*) FROM v_leaderboard) = (SELECT count(*) FROM participants));

-- За прегледа: класацията и последните цени.
SELECT place, name, is_bot, net_worth FROM v_leaderboard ORDER BY game_id, place;
SELECT ticker, price FROM v_last_price ORDER BY ticker;
