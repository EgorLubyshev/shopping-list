package com.lubyshev.shoppinglist;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Адаптер списка: категории, пункты, блок «N выполнено».
 *
 * В списке три разных макета (строка пункта, заголовок выполненных, разделитель),
 * поэтому обязательно переопределены getViewTypeCount()/getItemViewType(): без этого
 * ListView отдаёт переиспользованную вью одного макета другому, findViewById()
 * возвращает null — и приложение падает с NullPointerException.
 * Дополнительно каждый getView() перепроверяет макет convertView и пересоздаёт вью,
 * если она от другого типа строки.
 *
 * При перетаскивании подсвечиваются две вещи: зелёная полоска у строки-цели
 * (перенос в категорию) и линия места вставки (перестановка внутри категории).
 */
public class ListAdapter extends BaseAdapter {

    public interface Callback {
        void onItemToggle(long itemId, boolean done);

        void onItemOpen(long itemId);

        void onCategoryOpen(long categoryId);

        void onCategoryAdd(long categoryId);

        void onCategoryToggle(long categoryId, boolean done);
    }

    private static class Holder {
        View frame;
        View root;
        View hl;
        View mark;
        ImageView cb;
        TextView title;
        TextView meta;
        TextView plus;

        Holder(View frame) {
            this.frame = frame;
            this.root = frame.findViewById(R.id.row_root);
            this.hl = this.root.findViewById(R.id.hl);
            this.mark = frame.findViewById(R.id.insert_mark);
            this.cb = (ImageView) this.root.findViewById(R.id.cb);
            this.title = (TextView) this.root.findViewById(R.id.title);
            this.meta = (TextView) this.root.findViewById(R.id.meta);
            this.plus = (TextView) this.root.findViewById(R.id.plus);
        }
    }

    private final Context ctx;
    private final Callback cb;
    private final LayoutInflater inflater;
    private final List<Row> rows = new ArrayList<Row>();
    private long highlightRowId = -1L;
    private long insertRowId = -1L;
    private boolean insertBefore = true;

    /** Гасит тап после свайпа: свайп уже переключил отметку, окно не открываем. */
    private boolean swipeClick;
    private final int baseIndent;
    private final int itemIndent;

    public ListAdapter(Context ctx, Callback cb) {
        this.ctx = ctx;
        this.cb = cb;
        this.inflater = LayoutInflater.from(ctx);
        this.baseIndent = ctx.getResources().getDimensionPixelSize(R.dimen.indent_base);
        this.itemIndent = ctx.getResources().getDimensionPixelSize(R.dimen.item_indent);
    }

    public void setRows(List<Row> newRows) {
        rows.clear();
        if (newRows != null) {
            rows.addAll(newRows);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return rows.size();
    }

    /** Три макета — три отдельных пула переиспользования вью. */
    @Override
    public int getViewTypeCount() {
        return 3;
    }

    @Override
    public int getItemViewType(int position) {
        Row row = rowAt(position);
        return row == null ? Row.VIEW_ITEM : row.viewType();
    }

    /** Строка по позиции с защитой от выхода за границы (список мог пересобраться). */
    public Row rowAt(int position) {
        if (position < 0 || position >= rows.size()) {
            return null;
        }
        return rows.get(position);
    }

    /** Подсветка строки-цели при перетаскивании (-1 — без подсветки). */
    public void setHighlight(long rowId) {
        if (highlightRowId == rowId) {
            return;
        }
        highlightRowId = rowId;
        notifyDataSetChanged();
    }

    public long highlightRowId() {
        return highlightRowId;
    }

    /**
     * Линия места вставки при перестановке внутри категории.
     *
     * @param rowId  строка, у которой показываем линию (-1 — убрать)
     * @param before true — линия сверху строки (перед пунктом), false — снизу
     */
    public void setInsertMark(long rowId, boolean before) {
        if (insertRowId == rowId && insertBefore == before) {
            return;
        }
        insertRowId = rowId;
        insertBefore = before;
        notifyDataSetChanged();
    }

    public long insertRowId() {
        return insertRowId;
    }

    // ------------------------------------------------------------------- свайп

    /** Пометить, что следующий тап — эхо свайпа и его надо проигнорировать. */
    public void setSwipeClick(boolean v) {
        swipeClick = v;
    }

    /** Сбросить гашение тапа: начался новый жест. */
    public void clearSwipeClick() {
        swipeClick = false;
    }

    /** Забрать гашение тапа (true — тап был эхом свайпа, его надо проигнорировать). */
    private boolean consumeSwipeClick() {
        boolean v = swipeClick;
        swipeClick = false;
        return v;
    }

    /**
     * Показывает ход свайпа: строка не едет за пальцем, но видно, куда уедет
     * пункт (зелёная полоса — в «N выполнено», серая — обратно в верхний
     * список), а чекбокс показывает будущее состояние пункта.
     */
    public void applySwipeVisual(View child, boolean targetDone) {
        if (child == null) {
            return;
        }
        // Полоса-подсказка: строка не едет за пальцем, поэтому подсветка идёт
        // по самой строке — видно, куда уедет пункт (зелёная — в «N выполнено»,
        // серая — обратно в верхний список).
        View root = child.findViewById(R.id.row_root);
        if (root != null) {
            root.setBackgroundColor(ctx.getResources().getColor(
                    targetDone ? R.color.accent : R.color.swipe_neutral));
        }
        ImageView check = (ImageView) child.findViewById(R.id.cb);
        if (check != null) {
            check.setImageResource(targetDone ? R.drawable.cb_on : R.drawable.cb_off);
        }
    }

    /** Убирает подсказку и возвращает чекбокс в реальное состояние. */
    public void resetSwipeVisual(View child, boolean done) {
        if (child == null) {
            return;
        }
        View root = child.findViewById(R.id.row_root);
        if (root != null) {
            root.setBackgroundResource(R.drawable.row_bg);
        }
        child.setBackground(null);
        ImageView check = (ImageView) child.findViewById(R.id.cb);
        if (check != null) {
            check.setImageResource(done ? R.drawable.cb_on : R.drawable.cb_off);
        }
    }

    @Override
    public Object getItem(int position) {
        return rowAt(position);
    }

    @Override
    public long getItemId(int position) {
        Row row = rowAt(position);
        return row == null ? -1L : row.id;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        Row row = rowAt(position);
        if (row == null) {
            return dividerView(null);
        }
        if (row.type == Row.DONE_HEADER) {
            return headerView(convertView, row);
        }
        if (row.type == Row.DIVIDER) {
            return dividerView(convertView);
        }
        return itemView(convertView, row);
    }

    private View itemView(View convertView, Row row) {
        View v = convertView;
        Object tag = v == null ? null : v.getTag();
        Holder holder = tag instanceof Holder ? (Holder) tag : null;
        if (holder == null) {
            // convertView мог прийти от другой строки списка — пересоздаём.
            v = inflater.inflate(R.layout.row, null);
            holder = new Holder(v);
            v.setTag(holder);
        }
        final Holder h = holder;

        // Заголовок категории — без отступа, продукт внутри категории — на один уровень
        // вправо. Продукты в блоке «N выполнено» встают на ту же вертикаль, что и
        // в верхнем списке; заголовок категории внутри блока не сдвигается.
        int left = baseIndent
                + (row.type == Row.ITEM || row.type == Row.DONE_ITEM ? itemIndent : 0);
        h.root.setPadding(left, h.root.getPaddingTop(),
                h.root.getPaddingRight(), h.root.getPaddingBottom());

        // Переиспользованная вью: сдвиг свайпа и полосу-подсказку сбрасываем.
        h.root.setTranslationX(0f);
        h.frame.setBackground(null);

        h.title.setText(row.title);
        h.meta.setText(row.meta);
        h.meta.setVisibility(row.meta == null || row.meta.isEmpty() ? View.GONE : View.VISIBLE);

        boolean doneRow = row.type == Row.DONE_ITEM;
        boolean catRow = row.type == Row.CATEGORY;
        boolean doneCatRow = row.type == Row.DONE_CATEGORY;

        boolean highlighted = row.id == highlightRowId && row.id > 0;
        if (h.hl != null) {
            h.hl.setVisibility(highlighted ? View.VISIBLE : View.GONE);
        }

        // Линия места вставки — только у пункта основного списка.
        boolean showMark = row.id == insertRowId && insertRowId > 0 && row.type == Row.ITEM;
        if (h.mark != null) {
            h.mark.setVisibility(showMark ? View.VISIBLE : View.GONE);
            if (showMark) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) h.mark.getLayoutParams();
                lp.gravity = insertBefore ? Gravity.TOP : Gravity.BOTTOM;
                h.mark.setLayoutParams(lp);
            }
        }

        final boolean checked = doneRow || row.checked;
        h.cb.setVisibility(doneCatRow ? View.GONE : View.VISIBLE);
        // Кнопка «+» есть только у строк категорий: создать продукт прямо в ней.
        h.plus.setVisibility(catRow ? View.VISIBLE : View.GONE);
        h.plus.setOnClickListener(null);
        h.cb.setImageResource(checked ? R.drawable.cb_on : R.drawable.cb_off);
        h.cb.setOnClickListener(null);
        h.title.setOnClickListener(null);
        h.title.setOnLongClickListener(null);

        int colorText = ctx.getResources().getColor(R.color.text);
        int colorDim = ctx.getResources().getColor(R.color.text_dim);
        int colorFaint = ctx.getResources().getColor(R.color.text_faint);

        if (catRow) {
            h.title.setTypeface(Typeface.DEFAULT_BOLD);
            h.title.setTextColor(colorText);
            h.title.setPaintFlags(h.title.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
        } else if (doneCatRow) {
            h.title.setTypeface(Typeface.DEFAULT);
            h.title.setTextColor(colorDim);
            h.title.setPaintFlags(h.title.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
        } else if (doneRow) {
            h.title.setTypeface(Typeface.DEFAULT);
            h.title.setTextColor(colorFaint);
            h.title.setPaintFlags(h.title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        } else {
            h.title.setTypeface(Typeface.DEFAULT);
            h.title.setTextColor(colorText);
            h.title.setPaintFlags(h.title.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
        }

        if (catRow) {
            final long categoryId = row.categoryId;
            h.cb.setOnClickListener(v1 -> {
                if (consumeSwipeClick()) {
                    return; // свайп по строке — тап гасим
                }
                cb.onCategoryToggle(categoryId, !checked);
            });
            h.title.setOnClickListener(v1 -> {
                if (consumeSwipeClick()) {
                    return; // свайп по строке — меню категории не открываем
                }
                cb.onCategoryOpen(categoryId);
            });
            h.plus.setOnClickListener(v1 -> cb.onCategoryAdd(categoryId));
        } else {
            final long itemId = row.id;
            h.cb.setOnClickListener(v1 -> {
                if (consumeSwipeClick()) {
                    return; // свайп уже переключил отметку — второй раз не переключаем
                }
                cb.onItemToggle(itemId, !checked);
            });
            h.title.setOnClickListener(v1 -> {
                if (consumeSwipeClick()) {
                    return; // свайп уже переключил отметку — «Изменить пункт» не открываем
                }
                cb.onItemOpen(itemId);
            });
            // долгое нажатие не перехватываем: его обрабатывает список (перетаскивание)
        }
        return v;
    }

    /**
     * Заголовок блока «N выполнено» — обычная неинтерактивная подпись.
     * Блок выполненного всегда раскрыт: стрелки нет, сворачивать нечего.
     */
    private View headerView(View convertView, Row row) {
        View v = convertView;
        if (v == null || v.findViewById(R.id.count) == null) {
            // convertView мог прийти от другой строки списка — пересоздаём.
            v = inflater.inflate(R.layout.row_done_header, null);
        }
        TextView count = (TextView) v.findViewById(R.id.count);
        count.setText(row.title);
        v.setOnClickListener(null);
        v.setClickable(false);
        return v;
    }

    private View dividerView(View convertView) {
        View v = convertView;
        if (v == null || v.findViewById(R.id.divider_root) == null) {
            // convertView мог прийти от другой строки списка — пересоздаём.
            v = inflater.inflate(R.layout.row_divider, null);
        }
        return v;
    }
}
