package com.lubyshev.shoppinglist;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Реализация Db поверх android.database.sqlite. */
public class AndroidDb implements Db {

    private final SQLiteDatabase db;

    public AndroidDb(SQLiteDatabase db) {
        this.db = db;
    }

    private static ContentValues toValues(Map<String, Object> values) {
        ContentValues cv = new ContentValues();
        for (Map.Entry<String, Object> e : values.entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            if (v == null) {
                cv.putNull(k);
            } else if (v instanceof Long) {
                cv.put(k, (Long) v);
            } else if (v instanceof Integer) {
                cv.put(k, (Integer) v);
            } else if (v instanceof Double) {
                cv.put(k, (Double) v);
            } else if (v instanceof Boolean) {
                cv.put(k, ((Boolean) v) ? 1 : 0);
            } else {
                cv.put(k, String.valueOf(v));
            }
        }
        return cv;
    }

    private static String[] toArgs(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        String[] out = new String[args.length];
        for (int i = 0; i < args.length; i++) {
            out[i] = String.valueOf(args[i]);
        }
        return out;
    }

    @Override
    public long insert(String table, Map<String, Object> values) {
        return db.insert(table, null, toValues(values));
    }

    @Override
    public int update(String table, Map<String, Object> values, String whereClause, Object[] args) {
        return db.update(table, toValues(values), whereClause, toArgs(args));
    }

    @Override
    public int delete(String table, String whereClause, Object[] args) {
        return db.delete(table, whereClause, toArgs(args));
    }

    @Override
    public List<Map<String, Object>> query(String sql, Object[] args) {
        Cursor c = db.rawQuery(sql, toArgs(args));
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        try {
            String[] cols = c.getColumnNames();
            while (c.moveToNext()) {
                Map<String, Object> row = new LinkedHashMap<String, Object>();
                for (int i = 0; i < cols.length; i++) {
                    switch (c.getType(i)) {
                        case Cursor.FIELD_TYPE_INTEGER:
                            row.put(cols[i], c.getLong(i));
                            break;
                        case Cursor.FIELD_TYPE_FLOAT:
                            row.put(cols[i], c.getDouble(i));
                            break;
                        case Cursor.FIELD_TYPE_STRING:
                            row.put(cols[i], c.getString(i));
                            break;
                        case Cursor.FIELD_TYPE_BLOB:
                            row.put(cols[i], c.getBlob(i));
                            break;
                        default:
                            row.put(cols[i], null);
                            break;
                    }
                }
                out.add(row);
            }
        } finally {
            c.close();
        }
        return out;
    }

    @Override
    public void exec(String sql) {
        db.execSQL(sql);
    }

    @Override
    public void begin() {
        db.beginTransaction();
    }

    @Override
    public void commit() {
        db.setTransactionSuccessful();
        db.endTransaction();
    }

    @Override
    public void rollback() {
        db.endTransaction();
    }

    @Override
    public void close() {
        db.close();
    }
}
