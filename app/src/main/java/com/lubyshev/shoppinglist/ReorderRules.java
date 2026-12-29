package com.lubyshev.shoppinglist;

import java.util.ArrayList;
import java.util.List;

/**
 * Правила перестановки продуктов внутри одной категории.
 *
 * Чистый класс без Android — поэтому проверяется в обычной JVM.
 * Три правила:
 *  - место вставки определяется половиной строки: палец выше середины —
 *    продукт встаёт перед целевым, ниже — после него;
 *  - переставлять можно только свой продукт своей категории (в блоке
 *    «N выполнено» порядок не важен, и туда ничего не переносится);
 *  - новый порядок — это текущий список без перетаскиваемого пункта,
 *    в который он вставлен перед целью или после неё.
 */
public final class ReorderRules {

    private ReorderRules() {
    }

    /**
     * Палец в верхней половине строки цели — продукт встаёт перед ней.
     *
     * @param fingerY   координата пальца по вертикали
     * @param rowTop    верх строки цели
     * @param rowBottom низ строки цели
     */
    public static boolean insertBefore(float fingerY, float rowTop, float rowBottom) {
        float mid = (rowTop + rowBottom) / 2f;
        return fingerY < mid;
    }

    /**
     * Можно ли переставить продукт на эту строку.
     *
     * @param target              строка под пальцем
     * @param draggedCategoryId   категория перетаскиваемого продукта
     * @param draggedItemId       id перетаскиваемого продукта
     */
    public static boolean isReorderTarget(Row target, long draggedCategoryId, long draggedItemId) {
        return target != null
                && target.type == Row.ITEM
                && target.categoryId == draggedCategoryId
                && target.id != draggedItemId;
    }

    /**
     * Новый порядок продуктов категории после перестановки.
     *
     * @param orderedIds текущий порядок (id продуктов)
     * @param draggedId  что перетаскивают
     * @param targetId   на что бросили
     * @param before     true — перед целью, false — после неё
     * @return новый порядок или null, если перестановка невозможна
     */
    public static List<Long> reorder(List<Long> orderedIds, long draggedId, long targetId, boolean before) {
        if (orderedIds == null) {
            return null;
        }
        Long dragged = Long.valueOf(draggedId);
        Long target = Long.valueOf(targetId);
        int from = orderedIds.indexOf(dragged);
        if (from < 0) {
            return null;
        }
        List<Long> rest = new ArrayList<Long>(orderedIds);
        rest.remove(from);
        int at = rest.indexOf(target);
        if (at < 0) {
            return null;
        }
        rest.add(before ? at : at + 1, dragged);
        return rest;
    }
}
