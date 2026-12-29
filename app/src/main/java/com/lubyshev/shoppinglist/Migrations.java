package com.lubyshev.shoppinglist;

/**
 * Миграции базы при обновлении приложения.
 *
 * Версия 5 (переход с 4): в таблице items появился столбец pos — номер пункта
 * внутри своей категории. Старые пункты получают номера по текущему порядку
 * показа (как пользователь их видел), поэтому после обновления ничего не
 * перемешивается и ничего не пропадает.
 *
 * Класс чистый: работает только через интерфейс Db, поэтому проверяется в JVM
 * на настоящем SQLite — и на телефоне, и в тестах работает один и тот же код.
 */
public final class Migrations {

    private Migrations() {
    }

    /**
     * Применяет миграции. Повторный вызов ничего не ломает:
     * столбец добавляется только если его ещё нет, номера пересчитываются
     * каждый раз по одному и тому же правилу.
     */
    public static void apply(Db db) {
        for (String sql : Schema.MIGRATIONS) {
            db.exec(sql);
        }
        // Совсем старые базы (до появления position) — достраиваем столбец.
        if (!hasColumn(db, "items", "position")) {
            db.exec("ALTER TABLE items ADD COLUMN position INTEGER NOT NULL DEFAULT 0");
            db.exec("UPDATE items SET position = (" + rankByCreatedAt() + ")");
        }
        // Номер пункта внутри категории — главное нововведение версии 5.
        if (!hasColumn(db, "items", "pos")) {
            db.exec("ALTER TABLE items ADD COLUMN pos INTEGER NOT NULL DEFAULT 0");
        }
        db.exec("UPDATE items SET pos = (" + rankByOrder() + ")");
        // Старый столбец position приводим к тому же значению, чтобы
        // в базе не осталось двух разных порядков.
        db.exec("UPDATE items SET position = pos");
    }

    /**
     * Есть ли столбец в таблице. Проверка через попытку выборки:
     * работает и в android.database.sqlite, и в JDBC-SQLite одинаково.
     */
    public static boolean hasColumn(Db db, String table, String column) {
        try {
            db.query("SELECT " + column + " FROM " + table + " LIMIT 1", null);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Номер пункта по порядку показа: position, затем время добавления, затем id. */
    private static String rankByOrder() {
        return "SELECT COUNT(*) FROM items i2"
                + " WHERE i2.category_id = items.category_id"
                + " AND (i2.position < items.position"
                + " OR (i2.position = items.position AND i2.created_at < items.created_at)"
                + " OR (i2.position = items.position AND i2.created_at = items.created_at"
                + " AND i2.id <= items.id))";
    }

    /** Номер пункта по времени добавления — для баз без столбца position. */
    private static String rankByCreatedAt() {
        return "SELECT COUNT(*) FROM items i2"
                + " WHERE i2.category_id = items.category_id"
                + " AND (i2.created_at < items.created_at"
                + " OR (i2.created_at = items.created_at AND i2.id <= items.id))";
    }
}
