package com.lubyshev.shoppinglist;

import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * Свайп по строке списка: отметка выполнения без прицеливания в чекбокс.
 *
 * Правило одно: любой свайп по строке продукта — вправо или влево —
 * переключает отметку «выполнено». Пункт переезжает из верхнего списка
 * в блок «N выполнено» или обратно. Направление на результат не влияет.
 *
 * Пока идёт свайп, видно, что произойдёт: строка едет за пальцем, полоса
 * показывает, куда уедет пункт (зелёная — в «N выполнено», серая — обратно
 * в верхний список), и чекбокс в строке показывает будущее состояние.
 *
 * Жест не требует идеальной горизонтали и не обязан начинаться вбок:
 *  - свайп засчитывается, когда горизонтальный ход превысил порог (60 dp),
 *    а вертикальный уход от точки касания остался в допуске (48 dp).
 *    Дуга «вверх-вправо» работает так же, как чистая горизонталь: раннее
 *    вертикальное движение больше не убивает свайп навсегда;
 *  - жест без горизонтального хода остаётся прокруткой списка, а жест,
 *    ушедший за вертикальный допуск, возвращается списку;
 *  - строка за пальцем не едет: во время жеста видно только, куда уедет
 *    пункт (зелёная полоса — в «N выполнено», серая — обратно наверх) и
 *    будущее состояние чекбокса; при отпускании отката нет — строка плавно
 *    исчезает, а в новом списке пункт появляется с анимацией;
 *  - как только палец заметно пошёл вбок, жест забирается свайпом
 *    (capturesGesture): список перестаёт прокручиваться, и строка под пальцем
 *    больше не уезжает — палец идёт по застывшим строкам и заканчивает на
 *    той, где остановился;
 *  - какая строка попадает под свайп, решает правило выбора строки:
 *    ROW_START (строка под пальцем в начале жеста) или ROW_END (строка под
 *    пальцем в момент, когда свайп засчитывается).
 *
 * Остальные жесты не ломаются: короткий тап по-прежнему открывает
 * «Изменить пункт», долгий тап — перетаскивание, вертикальное движение —
 * прокрутка списка.
 *
 * Правила жеста вынесены в чистый класс SwipeRules (проверяются в JVM),
 * здесь только разбор касаний и картинка.
 */
public class SwipeController {

    /** Жест не начался. */
    private static final int ST_IDLE = 0;

    /** Порог пройден: свайп готов, ждём отпускания пальца. */
    private static final int ST_ARMED = 1;

    /** Жест отменён (уход за допуск, началось перетаскивание). */
    private static final int ST_CANCELLED = 2;

    private final SwipeListView list;
    private final ListAdapter adapter;
    private final Repo repo;
    private final Runnable onChanged;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** Правило выбора строки: ROW_START или ROW_END. */
    private final int rowRule;

    private final float thresholdPx;
    private final float slopPx;
    private final float capturePx;
    private final float tolerancePx;

    private int state = ST_IDLE;
    private float downX;
    private float downY;
    private long rowId = -1L;
    private int rowType = -1;
    private View rowView;
    private boolean targetDone;

    /** Строка под пальцем в начале жеста. */
    private Row startRow;

    /** Палец пошёл вбок: долгий тап (перетаскивание) больше не начинается. */
    private boolean horizontalIntent;

    /** Жест принадлежит свайпу: список не прокручивается. */
    private boolean captured;

    /** Свайп засчитан: список не должен доводить жест до инерции. */
    private boolean swipeCommitted;

    /** Счётчик жестов: отложенное обновление списка делается только для своего жеста. */
    private int token;

    public SwipeController(SwipeListView list, ListAdapter adapter, Repo repo, Runnable onChanged) {
        this(list, adapter, repo, onChanged, SwipeRules.ROW_START);
    }

    /**
     * @param rowRule SwipeRules.ROW_START — строка под пальцем в начале жеста,
     *               SwipeRules.ROW_END — строка под пальцем в момент засчитывания
     */
    public SwipeController(SwipeListView list, ListAdapter adapter, Repo repo, Runnable onChanged,
                          int rowRule) {
        this.list = list;
        this.adapter = adapter;
        this.repo = repo;
        this.onChanged = onChanged;
        this.rowRule = rowRule;
        float density = list.getContext().getResources().getDisplayMetrics().density;
        this.thresholdPx = SwipeRules.THRESHOLD_DP * density;
        this.slopPx = ViewConfiguration.get(list.getContext()).getScaledTouchSlop();
        this.capturePx = this.slopPx;
        this.tolerancePx = SwipeRules.VERTICAL_TOLERANCE_DP * density;
    }

    /**
     * Идёт ли горизонтальный жест: палец уже пошёл вбок или порог пройден.
     * Пока жест горизонтальный, перетаскивание (долгий тап) начинаться
     * не должно — иначе оно перехватит свайп.
     */
    public boolean blocksLongPress() {
        return horizontalIntent || state == ST_ARMED;
    }

    /**
     * Держит ли свайп жест прямо сейчас.
     *
     * Пока свайп держит жест, список не прокручивается: иначе уход пальца
     * вверх или вниз превратил бы свайп в прокрутку и строка уехала бы
     * из-под пальца.
     */
    public boolean capturesGesture() {
        return captured;
    }

    /** Засчитан ли свайп (отметка переключена) в этом жесте. */
    public boolean swipeCommitted() {
        return swipeCommitted;
    }

    /** Готов ли свайп: порог пройден, ждём отпускания пальца. */
    public boolean swipeArmed() {
        return state == ST_ARMED;
    }

    /**
     * Отмена жеста: свайп не состоится. Вызывается, когда началось перетаскивание
     * (долгий тап) — перетаскивание остаётся перетаскиванием.
     */
    public void cancelGesture() {
        state = ST_CANCELLED;
        captured = false;
        restore();
    }

    // ------------------------------------------------------------- разбор жеста

    /**
     * Поток касаний списка. События не перехватываем: список и строки
     * обрабатывают их как обычно, поэтому тап, долгий тап и прокрутка
     * не ломаются.
     */
    public void onTouch(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                begin(ev);
                break;
            case MotionEvent.ACTION_MOVE:
                move(ev);
                break;
            case MotionEvent.ACTION_UP:
                end(ev);
                break;
            case MotionEvent.ACTION_CANCEL:
                cancelGesture();
                break;
            default:
                break;
        }
    }

    /** Палец опустился: запоминаем строку под ним. */
    private void begin(MotionEvent ev) {
        downX = ev.getX();
        downY = ev.getY();
        state = ST_IDLE;
        rowId = -1L;
        rowType = -1;
        rowView = null;
        startRow = null;
        targetDone = false;
        horizontalIntent = false;
        captured = false;
        swipeCommitted = false;
        token++;
        // Новый жест снимает гашение тапа от прошлого свайпа.
        adapter.clearSwipeClick();

        Row row = rowAt(downX, downY);
        if (row == null) {
            return;
        }
        startRow = row;
        rowId = row.id;
        rowType = row.type;
    }

    /** Палец идёт: следим за горизонтальным смещением. */
    private void move(MotionEvent ev) {
        if (state == ST_CANCELLED) {
            return;
        }
        float dx = ev.getX() - downX;
        float dy = ev.getY() - downY;

        // Палец ушёл за вертикальный допуск: жест возвращается списку,
        // свайпа больше не будет.
        if (!SwipeRules.withinVerticalTolerance(dy, tolerancePx)) {
            cancelGesture();
            return;
        }

        // Палец пошёл вбок: долгий тап (перетаскивание) больше не начинается.
        if (!horizontalIntent && SwipeRules.isSideways(dx, slopPx)) {
            horizontalIntent = true;
        }

        // Палец пошёл вбок: жест забирается свайпом. С этого момента
        // список не прокручивается — строка под пальцем не уезжает, жест
        // остаётся управляемым, а палец идёт по застывшим строкам.
        if (!captured && SwipeRules.shouldCapture(dx, capturePx)) {
            captured = true;
        }

        // Порог свайпа: горизонтальный ход превысил порог.
        int dir = SwipeRules.direction(dx, thresholdPx);
        if (dir == 0) {
            return; // порог ещё не пройден
        }
        if (state != ST_ARMED) {
            Row target = targetRow(ev);
            if (target == null || !SwipeRules.isSwipeable(target.type)) {
                // Строка на свайп не реагирует (категория, заголовок блока,
                // разделитель) — жест ничего не делает.
                cancelGesture();
                return;
            }
            rowId = target.id;
            rowType = target.type;
            View view = findRowView(rowId, rowType);
            if (view == null) {
                // Строка ушла из экрана — свайпа не будет.
                cancelGesture();
                return;
            }
            rowView = view;
            state = ST_ARMED;
        }
        // Пункт в верхнем списке уедет в «N выполнено», пункт из блока — обратно.
        targetDone = SwipeRules.movesToDone(rowType == Row.DONE_ITEM, rowType, dir);
        adapter.applySwipeVisual(rowView, targetDone);
    }

    /**
     * Строка, которая попадёт под свайп.
     *
     * ROW_START — та, что была под пальцем в начале жеста.
     * ROW_END — та, что под пальцем сейчас, когда свайп засчитывается.
     */
    private Row targetRow(MotionEvent ev) {
        return SwipeRules.pickRow(startRow, rowAt(ev.getX(), ev.getY()), rowRule);
    }

    /** Палец отпущен: свайп состоялся — переключаем отметку. */
    private void end(MotionEvent ev) {
        captured = false;
        if (state == ST_ARMED) {
            // Гасим тап: окно «Изменить пункт» после свайпа не открывается.
            adapter.setSwipeClick(true);
            swipeCommitted = true;
            commit();
        } else {
            if (horizontalIntent) {
                // Свайп по строке, которая на свайп не реагирует (категория,
                // заголовок блока, разделитель): тап тоже гасим, иначе строка
                // откроется как будто её нажали.
                adapter.setSwipeClick(true);
            }
            restore();
        }
        state = ST_IDLE;
    }

    // ----------------------------------------------------------------- результат

    /**
     * Сохраняем отметку и переносим пункт в другой список.
     *
     * Отката назад больше нет: строка за пальцем не ездила, поэтому при
     * отпускании она просто плавно исчезает, а в новом списке пункт
     * появляется с анимацией.
     */
    private void commit() {
        final long id = rowId;
        final boolean done = targetDone;
        final int myToken = token;

        // Состояние сохраняется в базе сразу.
        repo.setDone(id, done);

        final View root = rowView == null ? null : rowView.findViewById(R.id.row_root);
        if (root == null) {
            refreshList(id, done, myToken);
            return;
        }
        root.animate().alpha(0f).setDuration(180).withEndAction(new Runnable() {
            @Override
            public void run() {
                // Прозрачность возвращаем до перестроения списка: эту вью
                // может переиспользовать адаптер под другую строку.
                root.setAlpha(1f);
                refreshList(id, done, myToken);
            }
        }).start();
    }

    /** Перестраиваем список и показываем пункт в новом списке с анимацией. */
    private void refreshList(final long id, final boolean done, final int myToken) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (myToken != token) {
                    return; // начался другой жест — обновлять список уже не нужно
                }
                restore();
                onChanged.run();
                // Список перестроен: пункт показываем в новом списке.
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (myToken != token) {
                            return;
                        }
                        appear(id, done);
                    }
                }, 120);
            }
        });
    }

    /** Пункт появляется в новом списке: плавно проявляется. */
    private void appear(long id, boolean done) {
        View child = findRowView(id, done ? Row.DONE_ITEM : Row.ITEM);
        if (child == null) {
            return; // пункт не на экране — показывать нечего
        }
        View root = child.findViewById(R.id.row_root);
        if (root == null) {
            return;
        }
        root.setAlpha(0f);
        root.animate().alpha(1f).setDuration(220).start();
    }

    /** Возвращает строку на место и убирает подсказку. */
    private void restore() {
        if (rowView == null) {
            return;
        }
        adapter.resetSwipeVisual(rowView, rowType == Row.DONE_ITEM);
    }

    // ------------------------------------------------------------------ вспомогалки

    /** Строка списка под координатами. */
    private Row rowAt(float x, float y) {
        View child = childAt(x, y);
        if (child == null) {
            return null;
        }
        int index = list.indexOfChild(child);
        if (index < 0) {
            return null;
        }
        return adapter.rowAt(list.getFirstVisiblePosition() + index);
    }

    /** Вью списка под координатами. */
    private View childAt(float x, float y) {
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (x >= child.getLeft() && x <= child.getRight()
                    && y >= child.getTop() && y <= child.getBottom()) {
                return child;
            }
        }
        return null;
    }

    /** Вью строки с нужным id среди видимых детей списка. */
    private View findRowView(long id, int type) {
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            int index = list.indexOfChild(child);
            if (index < 0) {
                continue;
            }
            Row row = adapter.rowAt(list.getFirstVisiblePosition() + index);
            if (row != null && row.id == id && row.type == type) {
                return child;
            }
        }
        return null;
    }
}
