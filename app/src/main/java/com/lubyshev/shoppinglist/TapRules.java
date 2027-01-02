package com.lubyshev.shoppinglist;

/**
 * Что делает тап по строке списка.
 *
 * Название продукта — это по сути чекбокс: тап по нему отмечает пункт
 * выполненным (и повторный тап возвращает его обратно). Отдельного диалога
 * «Изменить пункт» в списке больше нет — переименование и удаление живут
 * в списке под шестерёнкой у категории.
 *
 * Правила вынесены отдельно от адаптера, чтобы их можно было проверить
 * обычным JVM-тестом: адаптер — android-код, а правила — обычная логика.
 */
public final class TapRules {

    private TapRules() {
    }

    /** Тап по названию пункта отмечает его выполненным (и снимает отметку). */
    public static boolean titleTogglesDone(int rowType) {
        return rowType == Row.ITEM || rowType == Row.DONE_ITEM;
    }

    /** Тап по названию категории открывает меню самой категории. */
    public static boolean titleOpensCategory(int rowType) {
        return rowType == Row.CATEGORY || rowType == Row.DONE_CATEGORY;
    }

    /** Шестерёнка есть только у строки категории в основном списке. */
    public static boolean hasGear(int rowType) {
        return rowType == Row.CATEGORY;
    }
}
