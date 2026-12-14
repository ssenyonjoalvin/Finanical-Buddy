"""Check explicit migrations against Room schemas using standard-library SQLite."""
import json
import re
import sqlite3
from pathlib import Path

root = Path(__file__).resolve().parents[1]
schemas = root / "app/schemas/com.example.financebuddy.data.FinanceDatabase"


def create(connection, schema):
    for entity in schema["entities"]:
        connection.execute(entity["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
        for index in entity.get("indices", []):
            connection.execute(index["createSql"].replace("${TABLE_NAME}", entity["tableName"]))


source = (root / "app/src/main/java/com/example/financebuddy/data/FinanceDatabase.java").read_text()
migrations = {}
for start, end, body in re.findall(r'MIGRATION_(\d+)_(\d+).*?void migrate[^\{]+\{(.*?)\n        \}', source, re.S):
    migrations[(int(start), int(end))] = re.findall(r'db\.execSQL\("([^"]+)"\)', body)


def seed(connection, schema, table, overrides=None):
    entity = next(e for e in schema["entities"] if e["tableName"] == table)
    values = {field["columnName"]: (
        1 if field["columnName"] == "id" else None if not field["notNull"] else
        0 if field["affinity"] == "INTEGER" else "original"
    ) for field in entity["fields"]}
    values.update(overrides or {})
    connection.execute(f'INSERT INTO "{table}" (' + ",".join(values) + ") VALUES ("
                       + ",".join("?" for _ in values) + ")", list(values.values()))


for first, last in [(1, 2), (2, 3), (1, 3)]:
    old = json.loads((schemas / f"{first}.json").read_text())["database"]
    new = json.loads((schemas / f"{last}.json").read_text())["database"]
    db, fresh = sqlite3.connect(":memory:"), sqlite3.connect(":memory:")
    db.execute("PRAGMA foreign_keys=ON")
    create(db, old)
    create(fresh, new)
    seed(db, old, "users")
    if first >= 2:
        seed(db, old, "scenario_plans")
        seed(db, old, "scenario_items", {"scenarioId": 1})
    for version in range(first, last):
        for sql in migrations[(version, version + 1)]:
            db.execute(sql)
    assert db.execute("SELECT COUNT(*) FROM users").fetchone()[0] == 1
    if first >= 2:
        assert db.execute("SELECT name FROM scenario_plans WHERE id=1").fetchone()[0] == "original"
        assert db.execute("SELECT scenarioId FROM scenario_items WHERE id=1").fetchone()[0] == 1
    actual_tables = {r[0] for r in db.execute("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")}
    assert actual_tables == {e["tableName"] for e in new["entities"]}
    for entity in new["entities"]:
        table = entity["tableName"]
        for pragma in ["table_info", "foreign_key_list", "index_list"]:
            actual = db.execute(f'PRAGMA {pragma}("{table}")').fetchall()
            expected = fresh.execute(f'PRAGMA {pragma}("{table}")').fetchall()
            assert sorted(actual) == sorted(expected), (table, pragma, actual, expected)
        for index in fresh.execute(f'PRAGMA index_list("{table}")').fetchall():
            name = index[1]
            assert db.execute(f'PRAGMA index_info("{name}")').fetchall() == fresh.execute(f'PRAGMA index_info("{name}")').fetchall(), name
    assert db.execute("PRAGMA foreign_key_check").fetchall() == []
    print(f'Migration {first} -> {last} matches Room schema for {len(new["entities"])} tables; existing records retained.')
    db.close()
    fresh.close()
