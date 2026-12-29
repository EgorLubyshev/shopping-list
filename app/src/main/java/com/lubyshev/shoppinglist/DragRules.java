package com.lubyshev.shoppinglist;

/**
 * Правила перетаскивания.
 *
 * Вложенности в приложении нет: продукт не может стать дочерним элементом
 * другого продукта, никаких «вложить в пункт» действий не существует.
 * Перетаскивание перемещает продукт только между категориями:
 *  - drop на строку категории — продукт переезжает в эту категорию;
 *  - drop на продукт другой категории — продукт переезжает в категорию
 *    этого продукта;
 *  - drop на продукт своей категории, в пустое место или в блок
 *    «N выполнено» — ничего не меняется.
 */
public final class DragRules {

    private DragRules() {
    }

    /**
     * Категория, в которую попадёт продукт при drop на строку target.
     * 0 — переезда нет (пустое место, блок «N выполнено», выполненный пункт).
     */
    public static long targetCategory(Row target) {
        if (target == null) {
            return 0L;
        }
        if (target.type == Row.CATEGORY || target.type == Row.ITEM) {
            return target.categoryId;
        }
        return 0L;
    }

    /**
     * Категория назначения с учётом текущей категории продукта.
     *
     * @param target          строка под пальцем
     * @param itemCategoryId  категория, в которой продукт лежит сейчас
     * @return категория назначения или 0, если ничего менять не нужно
     */
    public static long targetCategory(Row target, long itemCategoryId) {
        long cat = targetCategory(target);
        if (cat <= 0 || cat == itemCategoryId) {
            return 0L;
        }
        return cat;
    }
}
