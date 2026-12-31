package com.lubyshev.shoppinglist;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.ListView;

/**
 * Список, который отдаёт поток касаний контроллеру свайпа.
 *
 * События смотрим в dispatchTouchEvent(): сюда они попадают всегда,
 * до того как их увидит строка или сам список.
 *
 * Пока жест держит свайп (capturesGesture), список перестаёт прокручиваться:
 * иначе уход пальца вверх или вниз превращал бы свайп в прокрутку — строка
 * уезжала бы из-под пальца и отметка не срабатывала бы. Всё остальное
 * (короткий тап, долгий тап, прокрутка) работает как раньше.
 *
 * Когда свайп засчитан, список получает отмену касания вместо отпускания:
 * иначе AbsListView доведёт прерванную прокрутку до инерции (fling) и
 * список дёрнется вверх уже после отметки.
 */
public class SwipeListView extends ListView {

    private SwipeController controller;

    public SwipeListView(Context context) {
        super(context);
    }

    public SwipeListView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public SwipeListView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setSwipeController(SwipeController controller) {
        this.controller = controller;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (controller != null) {
            controller.onTouch(ev);
        }
        return super.dispatchTouchEvent(ev);
    }

    /**
     * Жест принадлежит свайпу: забираем его у строк, чтобы тап после свайпа
     * не открывал «Изменить пункт».
     *
     * Перехват нужен только когда свайп уже засчитан: тап с небольшим
     * смещением пальца вбок должен по-прежнему открывать «Изменить пункт».
     */
    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (controller != null && controller.swipeArmed()) {
            return true;
        }
        return super.onInterceptTouchEvent(ev);
    }

    /**
     * Пока жест держит свайп, список не прокручивается.
     *
     * Движения пальца вверх или вниз (дрожание руки) не должны отменять
     * свайп и не должны уводить список в прокрутку.
     */
    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (controller != null) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_UP && controller.swipeCommitted()) {
                // Свайп засчитан: список не должен довести прерванную
                // прокрутку до инерции — отменяем касание.
                MotionEvent cancel = MotionEvent.obtain(ev);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                try {
                    return super.onTouchEvent(cancel);
                } finally {
                    cancel.recycle();
                }
            }
            if (controller.capturesGesture()) {
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    return super.onTouchEvent(ev);
                }
                return true;
            }
        }
        return super.onTouchEvent(ev);
    }
}
