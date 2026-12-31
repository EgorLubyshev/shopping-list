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
 * Жест не должен требовать идеальной горизонтали:
 *  - ось жеста определяется один раз, когда палец сдвинулся дальше slop;
 *    горизонталь — значит свайп, вертикаль — прокрутка списка;
 *  - как только жест признан горизонтальным, он переходит под управление
 *    свайпа (capturesGesture): список в этот момент не прокручивается, и
 *    последующий уход пальца вверх или вниз свайп уже не отменяет;
 *  - уход пальца вверх/вниз в пределах VERTICAL_TOLERANCE_DP переживается
 *    молча, направление свайпа считается только по горизонтали;
 *  - если палец ушёл дальше допуска, жест возвращается списку — это снова
 *    прокрутка.
 *
 * Остальные жесты не ломаются: короткий тап по-прежнему открывает
 * «Изменить пункт», долгий тап — перетаскивание, вертикальное движение —
 * прокрутка списка. События перехватываются только пока жест держит свайп.
 *
 * Правила жеста вынесены в чистый класс SwipeRules (проверяются в JVM),
 * здесь только разбор касаний и картинка.
 */
public class SwipeController {

    /** Жест не начался. */
    private static final int ST_IDLE = 0;

    /** Порог пройден: свайп готов, ждём отпускания пальца. */
    private static final int ST_ARMED = 1;

    /** Жест отменён (вертикальное движение, список проскроллили, началось перетаскивание). */
    private static final int ST_CANCELLED = 2;

    private final SwipeListView list;
    private final ListAdapter adapter;
    private final Repo repo;
    private final Runnable onChanged;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final float thresholdPx;
    private final float slopPx;
    private final float marginPx;
    private final float tolerancePx;

    private int state = ST_IDLE;
    private float downX;
    private float downY;
    private long rowId = -1L;
    private int rowType = -1;
    private View rowView;
    private boolean targetDone;

    /** Палец пошёл вбок: долгий тап (перетаскивание) больше не начинается. */
    private boolean horizontalIntent;

    /** Жест принадлежит свайпу: список не прокручивается. */
    private boolean captured;

    /** Ось жеста определена: дальше вертикаль/горизонталь не пересматриваются. */
    private boolean axisDecided;

    /** Счётчик жестов: отложенное обновление списка делается только для своего жеста. */
    private int token;

    public SwipeController(SwipeListView list, ListAdapter adapter, Repo repo, Runnable onChanged) {
        this.list = list;
        this.adapter = adapter;
        this.repo = repo;
        this.onChanged = onChanged;
        float density = list.getContext().getResources().getDisplayMetrics().density;
        this.thresholdPx = SwipeRules.THRESHOLD_DP * density;
        this.slopPx = ViewConfiguration.get(list.getContext()).getScaledTouchSlop();
        this.marginPx = SwipeRules.SWIPE_MARGIN_DP * density;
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
        targetDone = false;
        horizontalIntent = false;
        captured = false;
        axisDecided = false;
        token++;
        // Новый жест снимает гашение тапа от прошлого свайпа.
        adapter.clearSwipeClick();

        View child = childAt(downX, downY);
        if (child == null) {
            return;
        }
        int index = list.indexOfChild(child);
        if (index < 0) {
            return;
        }
        Row row = adapter.rowAt(list.getFirstVisiblePosition() + index);
        if (row == null || !SwipeRules.isSwipeable(row.type)) {
            return; // строки категорий, заголовок блока и разделители не реагируют
        }
        rowId = row.id;
        rowType = row.type;
        rowView = child;
    }

    /** Палец идёт: следим за горизонтальным смещением. */
    private void move(MotionEvent ev) {
        if (state == ST_CANCELLED) {
            return;
        }
        float dx = ev.getX() - downX;
        float dy = ev.getY() - downY;

        // Ось жеста определяется один раз: сначала пошли вверх-вниз — это прокрутка,
        // сначала вбок — это свайп, и долгий тап (перетаскивание) не должен его перехватить.
        if (!axisDecided) {
            if (SwipeRules.isVerticalMove(dx, dy, slopPx, marginPx)) {
                axisDecided = true;
                cancelGesture();
                return;
            }
            if (SwipeRules.isHorizontalMove(dx, dy, slopPx, marginPx)) {
                axisDecided = true;
                horizontalIntent = true;
                if (!capture()) {
                    return;
                }
            } else {
                // Жест ещё не определился: ждём, куда пойдёт палец.
                return;
            }
        }
        if (rowView == null) {
            // Строка на свайп не реагирует (категория, заголовок блока, разделитель).
            return;
        }

        if (!SwipeRules.withinVerticalTolerance(dy, tolerancePx)) {
            // Палец ушёл далеко вверх или вниз — это уже прокрутка, а не свайп.
            // Жест возвращаем списку.
            cancelGesture();
            return;
        }

        int dir = SwipeRules.direction(dx, thresholdPx);
        if (dir == 0) {
            return; // порог ещё не пройден
        }
        if (state != ST_ARMED) {
            if (SwipeRules.action(rowType, dir) == SwipeRules.ACTION_NONE) {
                cancelGesture();
                return;
            }
            state = ST_ARMED;
        }
        // Пункт в верхнем списке уедет в «N выполнено», пункт из блока — обратно.
        targetDone = SwipeRules.movesToDone(rowType == Row.DONE_ITEM, rowType, dir);
        adapter.applySwipeVisual(rowView, dx, targetDone);
    }

    /**
     * Жест переходит под управление свайпа: список больше не прокручивается.
     *
     * Пока жест не определился, список мог подвинуться — строку под пальцем
     * уточняем по id. Если её уже нет на экране, свайпа не будет.
     */
    private boolean capture() {
        View child = findRowView(rowId, rowType);
        if (child == null) {
            cancelGesture();
            return false;
        }
        rowView = child;
        captured = true;
        return true;
    }

    /** Палец отпущен: свайп состоялся — переключаем отметку. */
    private void end(MotionEvent ev) {
        captured = false;
        if (state == ST_ARMED) {
            // Гасим тап: окно «Изменить пункт» после свайпа не открывается.
            adapter.setSwipeClick(true);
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

    /** Сохраняем отметку и плавно возвращаем строку на место. */
    private void commit() {
        final long id = rowId;
        final boolean done = targetDone;
        final int myToken = token;

        // Состояние сохраняется в базе сразу.
        repo.setDone(id, done);

        final View root = rowView == null ? null : rowView.findViewById(R.id.row_root);
        if (root != null) {
            root.animate().translationX(0f).setDuration(180).start();
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (myToken != token) {
                    return; // начался другой жест — обновлять список уже не нужно
                }
                restore();
                onChanged.run();
            }
        }, 200);
    }

    /** Возвращает строку на место и убирает подсказку. */
    private void restore() {
        if (rowView == null) {
            return;
        }
        adapter.resetSwipeVisual(rowView, rowType == Row.DONE_ITEM);
    }

    // ------------------------------------------------------------------ вспомогалки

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
