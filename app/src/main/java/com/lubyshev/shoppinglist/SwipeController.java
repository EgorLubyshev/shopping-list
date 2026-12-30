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
 * Остальные жесты не ломаются: события не перехватываются, поэтому короткий
 * тап по-прежнему открывает «Изменить пункт», долгий тап — перетаскивание,
 * вертикальное движение — прокрутка списка.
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

    private int state = ST_IDLE;
    private float downX;
    private float downY;
    private long rowId = -1L;
    private int rowType = -1;
    private View rowView;
    private boolean targetDone;

    /** Палец пошёл вбок: долгий тап (перетаскивание) больше не начинается. */
    private boolean horizontalIntent;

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
     * Отмена жеста: свайп не состоится. Вызывается, когда началось перетаскивание
     * (долгий тап) — перетаскивание остаётся перетаскиванием.
     */
    public void cancelGesture() {
        state = ST_CANCELLED;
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
            if (SwipeRules.isVerticalMove(dx, dy, slopPx)) {
                axisDecided = true;
                cancelGesture();
                return;
            }
            if (SwipeRules.isHorizontalMove(dx, dy, slopPx)) {
                axisDecided = true;
                horizontalIntent = true;
            }
        }
        if (rowView == null) {
            // Строка на свайп не реагирует (категория, заголовок блока, разделитель).
            return;
        }
        // Строка под пальцем сменилась (список проскроллили) — отмена.
        if (!sameRow(ev.getX(), ev.getY())) {
            cancelGesture();
            return;
        }

        int dir = SwipeRules.direction(dx, dy, thresholdPx);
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

    /** Палец отпущен: свайп состоялся — переключаем отметку. */
    private void end(MotionEvent ev) {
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

    /** Под пальцем всё ещё та же строка? */
    private boolean sameRow(float x, float y) {
        View child = childAt(x, y);
        if (child == null) {
            return false;
        }
        int index = list.indexOfChild(child);
        if (index < 0) {
            return false;
        }
        Row row = adapter.rowAt(list.getFirstVisiblePosition() + index);
        return row != null && row.id == rowId && row.type == rowType;
    }
}
