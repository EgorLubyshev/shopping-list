package com.lubyshev.shoppinglist;

import java.util.List;
import java.util.Map;

/**
 * Минимальный слой доступа к базе. Реализации:
 *  - AndroidDb  — android.database.sqlite (в приложении);
 *  - JdbcDb     — java.sql (тесты в JVM, те же самые SQL-строки).
 * Вся логика хранилища (Repo) работает только через этот интерфейс,
 * поэтому её можно проверять настоящим SQLite вне телефона.
 */
public interface Db {

    long insert(String table, Map<String, Object> values);

    int update(String table, Map<String, Object> values, String whereClause, Object[] args);

    int delete(String table, String whereClause, Object[] args);

    List<Map<String, Object>> query(String sql, Object[] args);

    void exec(String sql);

    void begin();

    void commit();

    void rollback();

    void close();

    static long lng(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v == null ? 0L : ((Number) v).longValue();
    }

    static int num(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v == null ? 0 : ((Number) v).intValue();
    }

    static double dbl(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v == null ? 0d : ((Number) v).doubleValue();
    }

    static String str(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v == null ? null : String.valueOf(v);
    }
}
