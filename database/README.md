# База данни (PostgreSQL 16)

Моделът и решенията зад него са описани в [docs/Phase1-Database.pdf](../docs/Phase1-Database.pdf).

| Файл | Какво прави |
| --- | --- |
| [schema.sql](schema.sql) | създава схемата `miniex`: типове, 12 таблици, индекси и два изгледа; може да се пуска многократно |
| [seed.sql](seed.sql) | примерна игра „Демо“: два сектора, три компании, двама играчи, два бота, една сделка и дивидент |
| [tests.sql](tests.sql) | 27 проверки: невъзможни данни, които базата трябва да откаже, и правилата на борсата върху примерните данни |

## Пускане с Docker

От папката на хранилището:

```bash
docker run -d --name miniex-db -e POSTGRES_PASSWORD=postgres -e POSTGRES_DB=miniex -v "$PWD/database:/sql:ro" postgres:16
docker exec miniex-db psql -U postgres -d miniex -f /sql/schema.sql
docker exec miniex-db psql -U postgres -d miniex -f /sql/seed.sql
docker exec miniex-db psql -U postgres -d miniex -v ON_ERROR_STOP=1 -f /sql/tests.sql
```

Всяка проверка печата `PASS`. При първата неуспешна скриптът спира с `FAIL` и причината.
