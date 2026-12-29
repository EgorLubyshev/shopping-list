package com.lubyshev.shoppinglist;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class DbHelper extends SQLiteOpenHelper {

    public static final String DB_NAME = "shopping.db";
    public static final int DB_VERSION = 5;

    public DbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        for (String ddl : Schema.DDL) {
            db.execSQL(ddl);
        }
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        for (String ddl : Schema.DDL) {
            db.execSQL(ddl);
        }
        // Версия 5: столбец pos (порядок пункта внутри категории) и заполнение
        // его текущим порядком показа. Вложенность обнуляется, старое состояние
        // свёртывания удаляется — всё это в Migrations.apply().
        Migrations.apply(new AndroidDb(db));
    }
}
