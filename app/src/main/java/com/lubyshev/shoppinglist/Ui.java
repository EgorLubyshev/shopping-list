package com.lubyshev.shoppinglist;

import android.content.Context;

/** Диалоги приложения — все на единой рамочке AppDialog. */
public final class Ui {

    private Ui() {
    }

    public interface TextCallback {
        void onText(String value);
    }

    /** Ввод названия (создание и переименование категории). */
    public static void input(Context ctx, String title, String initial, final TextCallback cb) {
        AppDialog.input(ctx, title, initial, value -> cb.onText(value));
    }

    /** Подтверждение действия. */
    public static void confirm(Context ctx, String title, String message, String positive, final Runnable action) {
        AppDialog.message(ctx, title, message, positive, action);
    }
}
