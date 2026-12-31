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
 *  - жест засчитывается, когда горизонтальный ход больше порога
 *    (по умолчанию 60 dp), а вертикальный уход от точки касания не больше
 *    допуска (VERTICAL_TOLERANCE_DP);
 *  - как жест начался — вверх, вниз или вбок — не важно: раннее вертикальное
 *    движение не убивает свайп навсегда, жест умеет «договорить» себя в свайп
 *    (например, палец пошёл вверх, а потом вправо по дуге);
 *  - жест без горизонтального хода остаётся прокруткой списка;
 *  - жест, ушедший за вертикальный допуск, возвращается списку;
 *  - какая строка попадает под свайп, решает правило выбора строки:
 *    ROW_START — строка под пальцем в начале жеста, ROW_END — строка под
 *    пальцем в момент, когда свайп засчитывается.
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
     * Допустимое вертикальное смещение пальца от точки касания, dp.
     *
     * Палец может уйти вверх или вниз на столько — свайп засчитывается.
     * Больше этого — жест возвращается списку (снова прокрутка).
     */
    public static final int VERTICAL_TOLERANCE_DP = 48;


    /** Строка под свайпом: та, что была под пальцем в начале жеста. */
    public static final int ROW_START = 0;

    /** Строка под свайпом: та, что под пальцем в момент засчитывания. */
    public static final int ROW_END = 1;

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
     * Пошёл ли палец вбок.
     *
     * Долгий тап (перетаскивание) после этого не начинается: иначе он
     * перехватит жест.
     */
    public static boolean isSideways(float dx, float slopPx) {
        return Math.abs(dx) > slopPx;
    }

    /**
     * Захватывать ли жест свайпом: палец пошёл вбок.
     *
     * Как только палец заметно сместился вбок, жест забирается свайпом:
     * список перестаёт прокручиваться, и строка под пальцем не уезжает —
     * палец идёт по застывшим строкам и заканчивает на той, где остановился.
     * Жест без горизонтального хода остаётся прокруткой списка.
     */
    public static boolean shouldCapture(float dx, float slopPx) {
        return Math.abs(dx) > slopPx;
    }

    /**
     * Уход пальца вверх или вниз во время свайпа не отменяет жест,
     * пока смещение в пределах допуска.
     */
    public static boolean withinVerticalTolerance(float dy, float tolerancePx) {
        return Math.abs(dy) <= tolerancePx;
    }

    /**
     * Засчитывается ли жест как свайп.
     *
     * Горизонтальный ход прошёл порог, а вертикальный уход от точки касания
     * остался в допуске. Как жест начался — вверх, вниз или вбок — не важно:
     * дуга «вверх-вправо» засчитывается так же, как чистая горизонталь.
     *
     * @param dx горизонтальное смещение пальца
     * @param dy вертикальное смещение пальца от точки касания
     * @param thresholdPx горизонтальный порог свайпа
     * @param tolerancePx допустимое вертикальное смещение
     */
    public static boolean isSwipeGesture(float dx, float dy, float thresholdPx, float tolerancePx) {
        if (Math.abs(dx) <= thresholdPx) {
            return false; // горизонтального хода не хватило — это прокрутка
        }
        return withinVerticalTolerance(dy, tolerancePx);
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
     * Какая строка попадает под свайп.
     *
     * ROW_START — строка под пальцем в начале жеста.
     * ROW_END — строка под пальцем в момент, когда свайп засчитывается.
     *
     * @param startRow строка под пальцем в начале жеста
     * @param endRow строка под пальцем в момент засчитывания (может быть null)
     * @param rule ROW_START или ROW_END
     */
    public static Row pickRow(Row startRow, Row endRow, int rule) {
        if (rule == ROW_END && endRow != null) {
            return endRow;
        }
        return startRow;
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
