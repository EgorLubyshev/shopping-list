package com.lubyshev.shoppinglist;

/**
 * Снимок карты покупателя.
 *
 * Файл лежит в приватном хранилище приложения (files/card_shots),
 * в базе хранится только имя файла и дата — как и остальные данные списка.
 */
public class CardShot {

    /** id строки в таблице card_shots. */
    public long id;

    /** Имя файла в приватном хранилище приложения. */
    public String file;

    /** Когда снимок добавлен (миллисекунды). */
    public long createdAt;
}
