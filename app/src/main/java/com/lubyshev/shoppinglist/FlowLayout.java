package com.lubyshev.shoppinglist;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

/**
 * Простая обёртка: раскладывает дочерние вью по рядам, переносит строку,
 * если следующий элемент не влезает. Своя реализация вместо AndroidX-библиотек.
 *
 * Ряды не наезжают друг на друга: следующий ряд начинается ниже нижнего края
 * предыдущего (плюс зазор), поэтому строка чипов никогда не режется пополам.
 */
public class FlowLayout extends ViewGroup {

    private int horizontalGap;
    private int verticalGap;
    private int measuredRowHeight;
    private int measuredRowStep;
    private int measuredRowCount;

    public FlowLayout(Context context) {
        super(context);
    }

    public FlowLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public FlowLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setGaps(int horizontal, int vertical) {
        this.horizontalGap = horizontal;
        this.verticalGap = vertical;
        requestLayout();
    }

    private int marginLeft(View child) {
        LayoutParams lp = child.getLayoutParams();
        return lp instanceof MarginLayoutParams ? ((MarginLayoutParams) lp).leftMargin : 0;
    }

    private int marginRight(View child) {
        LayoutParams lp = child.getLayoutParams();
        return lp instanceof MarginLayoutParams ? ((MarginLayoutParams) lp).rightMargin : 0;
    }

    private int marginTop(View child) {
        LayoutParams lp = child.getLayoutParams();
        return lp instanceof MarginLayoutParams ? ((MarginLayoutParams) lp).topMargin : 0;
    }

    private int marginBottom(View child) {
        LayoutParams lp = child.getLayoutParams();
        return lp instanceof MarginLayoutParams ? ((MarginLayoutParams) lp).bottomMargin : 0;
    }

    private int widthOf(View child) {
        return child.getMeasuredWidth() + marginLeft(child) + marginRight(child);
    }

    private int heightOf(View child) {
        return child.getMeasuredHeight() + marginTop(child) + marginBottom(child);
    }

    /** Высота одного ряда чипов. */
    public int rowHeight() {
        return measuredRowHeight;
    }

    /** Расстояние между началами соседних рядов. */
    public int rowStep() {
        return measuredRowStep;
    }

    /** Сколько рядов заняли чипы. */
    public int rowCount() {
        return measuredRowCount;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int available = width - getPaddingLeft() - getPaddingRight();

        int x = 0;
        int y = getPaddingTop();
        int rowBottom = 0;
        int rowHeight = 0;
        int rows = 1;
        int rowStep = 0;
        int prevRowTop = y;

        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == View.GONE) {
                continue;
            }
            measureChild(child, widthMeasureSpec, 0);
            int cw = widthOf(child);
            if (x > 0 && x + cw > available) {
                rowStep = y - prevRowTop;
                prevRowTop = y;
                x = 0;
                y = rowBottom + verticalGap;
                rowBottom = 0;
                rowHeight = 0;
                rows++;
            }
            int top = y + marginTop(child);
            int h = heightOf(child);
            x += cw + horizontalGap;
            if (h > rowHeight) {
                rowHeight = h;
            }
            if (top + h > rowBottom) {
                rowBottom = top + h;
            }
        }

        measuredRowHeight = rowHeight;
        measuredRowStep = rowStep > 0 ? rowStep : verticalGap;
        measuredRowCount = rows;

        int height = rowBottom + getPaddingBottom();
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int available = getWidth() - getPaddingLeft() - getPaddingRight();
        int x = getPaddingLeft();
        int y = getPaddingTop();
        int rowBottom = 0;

        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == View.GONE) {
                continue;
            }
            int cw = widthOf(child);
            if (x > getPaddingLeft() && x - getPaddingLeft() + cw > available) {
                x = getPaddingLeft();
                y = rowBottom + verticalGap;
                rowBottom = 0;
            }
            int left = x + marginLeft(child);
            int top = y + marginTop(child);
            child.layout(left, top, left + child.getMeasuredWidth(), top + child.getMeasuredHeight());
            x += cw + horizontalGap;
            int bottom = top + heightOf(child);
            if (bottom > rowBottom) {
                rowBottom = bottom;
            }
        }
    }
}
