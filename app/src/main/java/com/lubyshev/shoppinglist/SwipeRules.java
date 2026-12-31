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
 *    (по умолчанию 60 dp);
 *  - ось жеста определяется один раз: горизонталь значит свайп, вертикаль —
 *    прокрутка списка. Пока движение меньше «slop», направление не ищется:
 *    короткий тап остаётся тапом;
 *  - горизонтальное движение должно превосходить вертикальное на запас
 *    (SWIPE_MARGIN_DP), иначе жест ещё не считается свайпом: лёгкое дрожание
 *    пальца не должно превращать прокрутку в отметку и наоборот;
 *  - как только жест признан горизонтальным, вертикальное смещение пальца
 *    (вверх или вниз) его уже не отменяет: пока смещение в пределах
 *    VERTICAL_TOLERANCE_DP, свайп доезжает и засчитывается. Направление
 *    свайпа определяется только по горизонтальному смещению.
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

    /**
     * Запас горизонтали: насколько горизонтальное движение должно превосходить
     * вертикальное, чтобы жест считался свайпом, dp.
     */
    public static final int SWIPE_MARGIN_DP = 8;

    /**
     * Допустимое вертикальное смещение пальца во время свайпа, dp.
     *
     * Палец может уйти вверх или вниз на столько — свайп не отменяется.
     * Больше этого — жест считается прокруткой и возвращается списку.
     */
    public static final int VERTICAL_TOLERANCE_DP = 48;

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
     * Движение скорее вертикальное — это прокрутка списка, свайп не начинается.
     * Пока палец не сдвинулся дальше slop, направление не определяем:
     * иначе короткий тап с дрожанием пальца считался бы прокруткой.
     *
     * Вертикаль должна превосходить горизонталь на запас (marginPx), иначе
     * жест ещё не определился: лёгкий уход пальца вверх или вниз не должен
     * превращать свайп в прокрутку.
     *
     * @param slopPx минимальное смещение, с которого направление вообще ищется
     * @param marginPx запас, который горизонтальное движение должно иметь над вертикальным
     */
    public static boolean isVerticalMove(float dx, float dy, float slopPx, float marginPx) {
        float adx = Math.abs(dx);
        float ady = Math.abs(dy);
        if (ady <= slopPx) {
            return false;
        }
        return ady > adx + marginPx;
    }

    /**
     * Палец пошёл вбок: жест стал горизонтальным, значит это свайп, а не
     * прокрутка и не долгий тап. Долгий тап (перетаскивание) начинаться
     * уже не должен.
     *
     * @param slopPx минимальное смещение, с которого жест считается горизонтальным
     * @param marginPx запас, который горизонтальное движение должно иметь над вертикальным
     */
    public static boolean isHorizontalMove(float dx, float dy, float slopPx, float marginPx) {
        float adx = Math.abs(dx);
        float ady = Math.abs(dy);
        if (adx <= slopPx) {
            return false;
        }
        return adx > ady + marginPx;
    }

    /**
     * Уход пальца вверх или вниз во время свайпа не отменяет жест,
     * пока смещение в пределах допуска.
     *
     * @param dy вертикальное смещение пальца от точки касания
     * @param tolerancePx допустимое вертикальное смещение
     */
    public static boolean withinVerticalTolerance(float dy, float tolerancePx) {
        return Math.abs(dy) <= tolerancePx;
    }

    /**
     * Направление жеста: RIGHT, LEFT или 0 (свайп не сработал).
     *
     * Вертикальное смещение на направление не влияет: жест уже признан
     * горизонтальным, палец просто слегка ушёл вверх или вниз.
     *
     * @param dx горизонтальное смещение пальца
     * @param thresholdPx горизонтальное смещение, после которого жест считается свайпом
     */
    public static int direction(float dx, float thresholdPx) {
        float adx = Math.abs(dx);
        if (adx <= thresholdPx) {
            return 0; // порог строгий: срабатывает смещение больше порога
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
