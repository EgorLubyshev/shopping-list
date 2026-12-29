package com.lubyshev.shoppinglist;

/** Схема базы. Один источник правды для приложения и для JVM-тестов. */
public final class Schema {

    private Schema() {
    }

    public static final String[] DDL = {
            "CREATE TABLE IF NOT EXISTS categories ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "name TEXT NOT NULL UNIQUE,"
                    + "position INTEGER NOT NULL DEFAULT 0)",

            // Колонка parent_id остаётся, чтобы обновление поверх старой версии
            // не ломало базу, но вложенности больше нет: значение всегда NULL.
            // position — старый столбец порядка, pos — актуальный: номер пункта
            // внутри своей категории (нумерация отдельно по каждой категории).
            "CREATE TABLE IF NOT EXISTS items ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "name TEXT NOT NULL,"
                    + "category_id INTEGER NOT NULL,"
                    + "parent_id INTEGER,"
                    + "qty REAL,"
                    + "price REAL,"
                    + "done INTEGER NOT NULL DEFAULT 0,"
                    + "position INTEGER NOT NULL DEFAULT 0,"
                    + "pos INTEGER NOT NULL DEFAULT 0,"
                    + "created_at INTEGER NOT NULL)",

            "CREATE TABLE IF NOT EXISTS products ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "name TEXT NOT NULL UNIQUE,"
                    + "category_id INTEGER,"
                    + "qty REAL,"
                    + "price REAL,"
                    + "last_used INTEGER NOT NULL)",

            // Таблица настроек остаётся ради совместимости с прежними версиями:
            // состояние «свёрнут/развёрнут» больше не хранится (см. MIGRATIONS).
            "CREATE TABLE IF NOT EXISTS settings ("
                    + "key TEXT PRIMARY KEY,"
                    + "value TEXT)",

            // Снимки карт покупателя: файл в приватном хранилище + дата.
            // CREATE IF NOT EXISTS — обновление apk не теряет старые таблицы.
            "CREATE TABLE IF NOT EXISTS card_shots ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "file TEXT NOT NULL,"
                    + "created_at INTEGER NOT NULL)"
    };

    /**
     * Миграция при обновлении базы.
     *
     * Вложенность в приложении невозможна, поэтому у всех старых продуктов
     * parent_id обнуляется: бывшие дочерние пункты становятся обычными
     * плоскими пунктами своей категории и остаются на месте.
     *
     * Появление столбца pos (порядок пункта внутри категории) делает
     * отдельный шаг — см. Migrations.apply().
     */
    public static final String[] MIGRATIONS = {
            "UPDATE items SET parent_id = NULL",
            // Старое состояние «блок выполненого свёрнут» больше не нужно:
            // блок всегда раскрыт, настройка удаляется при обновлении.
            "DELETE FROM settings WHERE key = 'done_expanded'"
    };

    public static final String[] DEFAULT_CATEGORIES = {
            "Хлеб", "Мясо", "Овощи", "Фрукты", "Орехи", "Сладости",
            "Специи", "Кухня", "Напитки", "Ванна", "Другое", "Аптека"
    };
}
