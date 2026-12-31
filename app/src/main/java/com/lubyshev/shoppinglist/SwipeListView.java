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
     */
    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (controller != null && controller.capturesGesture()) {
            return true;
        }
        return super.onInterceptTouchEvent(ev);
    }

    /**
     * Пока жест держит свайп, список не прокручивается.
     *
     * Движения пальца вверх или вниз (дрожание руки) не должны отменять
     * свайп и не должны уводить список в прокрутку. Отпускание (UP/CANCEL)
     * списку отдаём: он сбрасывает внутреннее состояние касания.
     */
    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (controller != null && controller.capturesGesture()) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                return super.onTouchEvent(ev);
            }
            return true;
        }
        return super.onTouchEvent(ev);
    }
}
