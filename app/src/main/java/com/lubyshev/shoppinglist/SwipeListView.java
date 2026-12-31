package com.lubyshev.shoppinglist;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.ListView;

/**
 * Список покупок.
 *
 * Свайпа по строке больше нет: отметку выполнения ставит тап по длинному
 * чекбоксу (см. ListAdapter). Класс оставлен отдельным, на него ссылается
 * разметка activity_main.xml.
 */
public class SwipeListView extends ListView {

    public SwipeListView(Context context) {
        super(context);
    }

    public SwipeListView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public SwipeListView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }
}
