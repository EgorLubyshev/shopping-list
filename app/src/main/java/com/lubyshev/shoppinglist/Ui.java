package com.lubyshev.shoppinglist;

import android.content.Context;
import android.view.View;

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

    /**
     * Убирает полосы прокрутки, не ломая прокрутку.
     *
     * Полоса была серой линией у правого края списка: пользователь просил её убрать.
     * Крутим список как раньше, просто не рисуем полосу.
     */
    public static void hideScrollbars(View v) {
        if (v == null) {
            return;
        }
        v.setVerticalScrollBarEnabled(false);
        v.setHorizontalScrollBarEnabled(false);
    }
}
