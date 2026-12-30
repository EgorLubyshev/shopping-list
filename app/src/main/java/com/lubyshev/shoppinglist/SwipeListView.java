package com.lubyshev.shoppinglist;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.ListView;

/**
 * Список, который отдаёт поток касаний контроллеру свайпа.
 *
 * События смотрим в dispatchTouchEvent(): сюда они попадают всегда,
 * до того как их увидит строка или сам список. Ничего не перехватываем —
 * короткий тап, долгий тап (перетаскивание) и прокрутка работают как раньше.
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
}
