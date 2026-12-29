package com.lubyshev.shoppinglist;

/** Пункт списка: название, категория, отметка «куплено» и место в порядке. */
public class Item {
    public long id;
    public String name = "";
    public long categoryId;
    public boolean done;
    /** Номер пункта внутри своей категории (столбец pos) — актуальный порядок. */
    public int pos;
    /** Старый столбец position: держится в том же значении, что и pos. */
    public int position;
    public long createdAt;

    @Override
    public String toString() {
        return name;
    }
}
