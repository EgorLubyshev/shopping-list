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
 * Отметка выполнения ставится тапом по длинному чекбоксу: он занимает всю
 * строку, поэтому тап по любому месту строки переключает выполнение. Название
 * пункта — тоже зона отметки: тап по нему работает ровно как тап по чекбоксу.
 * Диалога «Изменить пункт» в списке больше нет: переименование и удаление
 * живут в списке под шестерёнкой у категории.
 *
 * При перетаскивании подсвечиваются две вещи: зелёная полоска у строки-цели
 * (перенос в категорию) и линия места вставки (перестановка внутри категории).
 */
public class ListAdapter extends BaseAdapter {

    public interface Callback {
        void onItemToggle(long itemId, boolean done);

        void onCategoryOpen(long categoryId);

        void onCategoryAdd(long categoryId);

        void onCategoryManage(long categoryId);

        void onCategoryToggle(long categoryId, boolean done);
    }

    private static class Holder {
        View frame;
        View root;
        View hl;
        View mark;
        View track;
        View content;
        ImageView cb;
        TextView title;
        TextView meta;
        TextView plus;
        ImageView gear;

        Holder(View frame) {
            this.frame = frame;
            this.root = frame.findViewById(R.id.row_root);
            this.hl = this.root.findViewById(R.id.hl);
            this.mark = frame.findViewById(R.id.insert_mark);
            this.track = this.root.findViewById(R.id.cb_track);
            this.content = this.root.findViewById(R.id.row_content);
            this.cb = (ImageView) this.root.findViewById(R.id.cb);
            this.title = (TextView) this.root.findViewById(R.id.title);
            this.meta = (TextView) this.root.findViewById(R.id.meta);
            this.plus = (TextView) this.root.findViewById(R.id.plus);
            this.gear = (ImageView) this.root.findViewById(R.id.gear);
        }
    }

    private final Context ctx;
    private final Callback cb;
    private final LayoutInflater inflater;
    private final List<Row> rows = new ArrayList<Row>();
    private long highlightRowId = -1L;
    private long insertRowId = -1L;
    private boolean insertBefore = true;

    private final int baseIndent;
    private final int itemIndent;
    private final int checkboxSize;
    private final int checkboxGap;

    public ListAdapter(Context ctx, Callback cb) {
        this.ctx = ctx;
        this.cb = cb;
        this.inflater = LayoutInflater.from(ctx);
        this.baseIndent = ctx.getResources().getDimensionPixelSize(R.dimen.indent_base);
        this.itemIndent = ctx.getResources().getDimensionPixelSize(R.dimen.item_indent);
        this.checkboxSize = ctx.getResources().getDimensionPixelSize(R.dimen.checkbox_size);
        this.checkboxGap = ctx.getResources().getDimensionPixelSize(R.dimen.checkbox_gap);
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
     * @param rowId строка, у которой показываем линию (-1 — убрать)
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

        boolean doneRow = row.type == Row.DONE_ITEM;
        boolean catRow = row.type == Row.CATEGORY;
        boolean doneCatRow = row.type == Row.DONE_CATEGORY;
        boolean itemRow = row.type == Row.ITEM || doneRow;

        // Отступ: категория — без уровня, продукт — на один уровень вправо.
        // Продукты в блоке «N выполнено» встают на ту же вертикаль, что и в
        // верхнем списке; заголовок категории внутри блока не сдвигается.
        int indent = baseIndent + (itemRow ? itemIndent : 0);

        // Иконка состояния: у пункта — на уровень глубже заголовка категории.
        FrameLayout.LayoutParams cbLp = (FrameLayout.LayoutParams) h.cb.getLayoutParams();
        cbLp.width = checkboxSize;
        cbLp.height = checkboxSize;
        cbLp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        cbLp.leftMargin = indent;
        h.cb.setLayoutParams(cbLp);

        // Полоска строки-цели при перетаскивании — у того же левого края.
        FrameLayout.LayoutParams hlLp = (FrameLayout.LayoutParams) h.hl.getLayoutParams();
        hlLp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        hlLp.leftMargin = indent;
        h.hl.setLayoutParams(hlLp);

        // Длинный чекбокс во всю ширину строки: тап по строке (кроме названия
        // и «+») переключает выполнение пункта.
        h.track.setVisibility(itemRow ? View.VISIBLE : View.GONE);
        h.track.setBackgroundResource(doneRow ? R.drawable.cb_track_on : R.drawable.cb_track_off);

        // Название, шестерёнка и «+» стоят поверх длинного чекбокса: это
        // отдельные нажатые зоны.
        int contentLeft = indent + (doneCatRow ? 0 : checkboxSize + checkboxGap);
        h.content.setPadding(contentLeft, h.content.getPaddingTop(),
                h.content.getPaddingRight(), h.content.getPaddingBottom());

        h.title.setText(row.title);
        h.meta.setText(row.meta);
        h.meta.setVisibility(row.meta == null || row.meta.isEmpty() ? View.GONE : View.VISIBLE);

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
        // Шестерёнка — правка списка продуктов категории, тоже только у категории.
        h.gear.setVisibility(TapRules.hasGear(row.type) ? View.VISIBLE : View.GONE);
        h.gear.setOnClickListener(null);
        h.cb.setImageResource(checked ? R.drawable.cb_on : R.drawable.cb_off);
        h.cb.setOnClickListener(null);
        h.track.setOnClickListener(null);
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
            // Выполненный пункт: приглушённый цвет, но без зачёркивания —
            // название должно оставаться читаемым.
            h.title.setTypeface(Typeface.DEFAULT);
            h.title.setTextColor(colorFaint);
            h.title.setPaintFlags(h.title.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
        } else {
            h.title.setTypeface(Typeface.DEFAULT);
            h.title.setTextColor(colorText);
            h.title.setPaintFlags(h.title.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
        }

        if (catRow) {
            final long categoryId = row.categoryId;
            h.cb.setOnClickListener(v1 -> cb.onCategoryToggle(categoryId, !checked));
            h.title.setOnClickListener(v1 -> cb.onCategoryOpen(categoryId));
            h.plus.setOnClickListener(v1 -> cb.onCategoryAdd(categoryId));
            // Шестерёнка: список продуктов категории (переименование и удаление).
            h.gear.setOnClickListener(v1 -> cb.onCategoryManage(categoryId));
        } else {
            final long itemId = row.id;
            h.cb.setOnClickListener(v1 -> cb.onItemToggle(itemId, !checked));
            // Длинный чекбокс: тап в любом месте строки.
            h.track.setOnClickListener(v1 -> cb.onItemToggle(itemId, !checked));
            // Название пункта — тот же чекбокс: тап по нему отмечает пункт
            // выполненным, повторный тап возвращает его обратно.
            h.title.setOnClickListener(v1 -> cb.onItemToggle(itemId, !checked));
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
        TextView count = v.findViewById(R.id.count);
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
