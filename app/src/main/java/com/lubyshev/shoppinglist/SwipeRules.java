package com.lubyshev.shoppinglist;

/**
 * Правила свайпа по строке списка.
 *
 * Чистый класс без Android — поэтому проверяется в обычной JVM.
 *
 * Правило одно: любой свайп по строке продукта — вправо или влево —
 * переключает отметку «выполнено». Пункт переезжает из верхнего списка
 * в блок «N выполнено» или обратно. Направление на результат не влияет:
 * в верхнем списке оба направления отмечают пункт выполненным, в нижнем
 * блоке оба направления снимают отметку. Запоминать правило по месту не надо.
 *
 * Правила жеста:
 *  - свайп работает только по строкам продуктов (обычный пункт и пункт
 *    из блока «N выполнено»); строки категорий, заголовок блока, разделители
 *    и шапка не реагируют;
 *  - жест срабатывает, когда горизонтальное смещение больше порога
 *    (по умолчанию 60 dp) и движение скорее горизонтальное;
 *  - если движение скорее вертикальное — жест отменяется, список скроллится;
 *  - пока палец не сдвинулся дальше «slop», направление не определяется:
 *    короткий тап остаётся тапом.
 */
public final class SwipeRules {

    /** Жест ничего не делает. */
    public static final int ACTION_NONE = 0;

    /** Жест переключает отметку «выполнено». */
    public static final int ACTION_TOGGLE = 1;

    /** Свайп вправо. */
    public static final int RIGHT = 1;

    /** Свайп влево. */
    public static final int LEFT = -1;

    /** Порог срабатывания свайпа, dp. */
    public static final int THRESHOLD_DP = 60;

    private SwipeRules() {
    }

    /**
     * На какие строки свайп действует: только пункты — обычные и из блока
     * «N выполнено». Строка категории, заголовок блока и разделитель — нет.
     */
    public static boolean isSwipeable(int rowType) {
        return rowType == Row.ITEM || rowType == Row.DONE_ITEM;
    }

    /**
     * Движение скорее вертикальное — жест отменяется, список скроллится.
     * Пока палец не сдвинулся дальше slop, направление не определяем:
     * иначе короткий тап с дрожанием пальца считался бы вертикальным.
     *
     * @param slopPx минимальное смещение, с которого направление вообще ищется
     */
    public static boolean isVerticalMove(float dx, float dy, float slopPx) {
        float adx = Math.abs(dx);
        float ady = Math.abs(dy);
        if (adx < slopPx && ady < slopPx) {
            return false;
        }
        return ady >= adx; // по диагонали тоже считаем вертикалью
    }

    /**
     * Палец пошёл вбок: жест стал горизонтальным, значит это свайп, а не
     * долгий тап. Долгий тап (перетаскивание) начинаться уже не должен.
     *
     * @param slopPx минимальное смещение, с которого жест считается горизонтальным
     */
    public static boolean isHorizontalMove(float dx, float dy, float slopPx) {
        float adx = Math.abs(dx);
        float ady = Math.abs(dy);
        if (adx <= slopPx) {
            return false;
        }
        return ady < adx; // строго вбок: по диагонали жест не горизонтальный
    }

    /**
     * Направление жеста: RIGHT, LEFT или 0 (свайп не сработал).
     *
     * @param thresholdPx горизонтальное смещение, после которого жест считается свайпом
     */
    public static int direction(float dx, float dy, float thresholdPx) {
        float adx = Math.abs(dx);
        float ady = Math.abs(dy);
        if (adx <= thresholdPx) {
            return 0; // порог строгий: срабатывает смещение больше порога
        }
        if (ady >= adx) {
            return 0; // скорее вертикальное движение — это прокрутка, а не свайп
        }
        return dx > 0f ? RIGHT : LEFT;
    }

    /**
     * Что делает жест по строке данного типа.
     * ACTION_TOGGLE — переключить отметку, ACTION_NONE — ничего не делать.
     */
    public static int action(int rowType, int direction) {
        if (direction == 0 || !isSwipeable(rowType)) {
            return ACTION_NONE;
        }
        return ACTION_TOGGLE;
    }

    /**
     * Состояние пункта после свайпа: отметка переключается в любом направлении.
     *
     * @param doneNow  отмечен ли пункт сейчас
     * @param rowType  тип строки
     * @param direction направление жеста (RIGHT/LEFT/0)
     * @return новое состояние отметки
     */
    public static boolean targetDone(boolean doneNow, int rowType, int direction) {
        if (action(rowType, direction) == ACTION_NONE) {
            return doneNow;
        }
        return !doneNow;
    }

    /**
     * Уедет ли пункт после свайпа в блок «N выполнено» (true) или обратно
     * в верхний список (false). Это же значение задаёт цвет полосы-подсказки:
     * зелёный — в «N выполнено», серый — обратно.
     */
    public static boolean movesToDone(boolean doneNow, int rowType, int direction) {
        return targetDone(doneNow, rowType, direction);
    }
}
