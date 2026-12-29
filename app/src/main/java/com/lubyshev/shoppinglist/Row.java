package com.lubyshev.shoppinglist;

/** Одна строка экрана списка. */
public class Row {
    public static final int CATEGORY = 0;
    public static final int ITEM = 1;
    public static final int DONE_HEADER = 2;
    public static final int DONE_CATEGORY = 3;
    public static final int DONE_ITEM = 4;
    public static final int DIVIDER = 5;

    public int type;
    public String title = "";
    public String meta = "";
    public long id;
    public long categoryId;
    public boolean checked;

    /** Типы макетов для ListView: у каждого типа свой пул переиспользования вью. */
    public static final int VIEW_ITEM = 0;
    public static final int VIEW_HEADER = 1;
    public static final int VIEW_DIVIDER = 2;

    /**
     * Тип макета строки. Разные типы обязаны иметь разные пулы переиспользования вью,
     * иначе ListView отдаст заголовку «N выполнено» строку пункта (и наоборот),
     * findViewById() вернёт null и приложение упадёт с NullPointerException.
     */
    public int viewType() {
        if (type == DONE_HEADER) {
            return VIEW_HEADER;
        }
        if (type == DIVIDER) {
            return VIEW_DIVIDER;
        }
        return VIEW_ITEM;
    }
}
