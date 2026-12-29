package com.lubyshev.shoppinglist;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.RectF;
import android.view.DragEvent;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ListView;

import java.util.ArrayList;
import java.util.List;

/**
 * Перетаскивание в списке покупок:
 *  - продукт можно перенести в другую категорию: drop над строкой категории или
 *    над продуктом другой категории;
 *  - категорию можно переставить, порядок сохраняется в базе.
 *
 * Вложенности нет: продукт не может стать дочерним элементом другого продукта.
 * Drop над продуктом своей категории, в пустое место или в блок «N выполнено»
 * ничего не меняет.
 *
 * Только штатные API: startDrag + DragShadowBuilder + OnDragListener + OnItemLongClickListener.
 * В блоке «N выполнено» перетаскивание не работает, drop по выполненной категории игнорируется.
 */
public class DragController implements View.OnDragListener, AdapterView.OnItemLongClickListener {

    private static final String MIME = "application/vnd.shoppinglist.row";
    private static final String ITEM_PREFIX = "i:";
    private static final String CATEGORY_PREFIX = "c:";

    private final ListView list;
    private final ListAdapter adapter;
    private final Repo repo;
    private final Runnable onChanged;

    public DragController(ListView list, ListAdapter adapter, Repo repo, Runnable onChanged) {
        this.list = list;
        this.adapter = adapter;
        this.repo = repo;
        this.onChanged = onChanged;
    }

    // ------------------------------------------------------------- начало жеста

    @Override
    public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
        Row row = adapter.rowAt(position);
        if (row == null) {
            return false;
        }
        if (row.type == Row.ITEM) {
            return startDrag(view, row, ITEM_PREFIX);
        }
        if (row.type == Row.CATEGORY) {
            return startDrag(view, row, CATEGORY_PREFIX);
        }
        // выполненные пункты, заголовок блока и разделитель не перетаскиваются
        return false;
    }

    private boolean startDrag(View view, Row row, String prefix) {
        ClipData data = ClipData.newPlainText(MIME, prefix + row.id);
        View.DragShadowBuilder shadow = new RowShadowBuilder(view, row.title);
        try {
            return view.startDrag(data, shadow, row, 0);
        } catch (RuntimeException e) {
            return false;
        }
    }

    // --------------------------------------------------------------- приём жеста

    @Override
    public boolean onDrag(View v, DragEvent event) {
        switch (event.getAction()) {
            case DragEvent.ACTION_DRAG_STARTED:
                return event.getClipDescription() != null
                        && event.getClipDescription().hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN);
            case DragEvent.ACTION_DRAG_ENTERED:
            case DragEvent.ACTION_DRAG_LOCATION:
                highlightAt(event.getX(), event.getY());
                return true;
            case DragEvent.ACTION_DRAG_EXITED:
            case DragEvent.ACTION_DRAG_ENDED:
                adapter.setHighlight(-1L);
                return true;
            case DragEvent.ACTION_DROP:
                Row target = rowAt(event.getX(), event.getY());
                adapter.setHighlight(-1L);
                if (target != null && event.getClipData() != null) {
                    drop(target, event.getClipData());
                }
                return true;
            default:
                return false;
        }
    }

    private void highlightAt(float x, float y) {
        Row row = rowAt(x, y);
        if (row == null || (row.type != Row.CATEGORY && row.type != Row.ITEM)) {
            adapter.setHighlight(-1L);
            return;
        }
        adapter.setHighlight(row.id);
    }

    /** Строка под пальцем: позиция адаптера по координатам вью списка. */
    private Row rowAt(float x, float y) {
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (x >= child.getLeft() && x <= child.getRight()
                    && y >= child.getTop() && y <= child.getBottom()) {
                return adapter.rowAt(list.getFirstVisiblePosition() + i);
            }
        }
        return null;
    }

    // ------------------------------------------------------------------- drop

    private void drop(Row target, ClipData clip) {
        CharSequence text = clip.getItemAt(0) != null ? clip.getItemAt(0).getText() : null;
        if (text == null) {
            return;
        }
        String payload = text.toString();

        if (payload.startsWith(ITEM_PREFIX)) {
            long itemId = Long.parseLong(payload.substring(ITEM_PREFIX.length()));
            Item dragged = repo.item(itemId);
            long from = dragged == null ? 0L : dragged.categoryId;
            // Над категорией — переезд в неё; над продуктом другой категории —
            // переезд в категорию этого продукта. Вложенность невозможна.
            long to = DragRules.targetCategory(target, from);
            if (to > 0 && repo.moveItemToCategory(itemId, to)) {
                onChanged.run();
            }
            // над продуктом своей категории, в пустоте или в блоке выполненного —
            // ничего не меняем
            return;
        }

        if (payload.startsWith(CATEGORY_PREFIX)) {
            long categoryId = Long.parseLong(payload.substring(CATEGORY_PREFIX.length()));
            long targetCategory = -1L;
            if (target.type == Row.CATEGORY || target.type == Row.ITEM) {
                targetCategory = target.categoryId;
            }
            if (targetCategory <= 0) {
                return;
            }
            reorderCategory(categoryId, targetCategory);
        }
    }

    /** Переставляет категорию на место той, над которой её отпустили. */
    private void reorderCategory(long draggedId, long targetCategoryId) {
        if (draggedId == targetCategoryId) {
            return;
        }
        List<Category> cats = repo.categories();
        List<Long> ids = new ArrayList<Long>();
        for (Category c : cats) {
            ids.add(Long.valueOf(c.id));
        }
        int targetIndex = ids.indexOf(Long.valueOf(targetCategoryId));
        if (targetIndex < 0) {
            return;
        }
        ids.remove(Long.valueOf(draggedId));
        if (targetIndex > ids.size()) {
            targetIndex = ids.size();
        }
        ids.add(targetIndex, Long.valueOf(draggedId));
        repo.reorderCategories(ids);
        onChanged.run();
    }

    // -------------------------------------------------------------- тень пункта

    /** Полупрозрачная «тень» пункта, которая едет за пальцем. */
    private static class RowShadowBuilder extends View.DragShadowBuilder {
        private final Context ctx;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String label;
        private final int width;
        private final int height;

        RowShadowBuilder(View view, String label) {
            super(view);
            Context context = view.getContext();
            this.ctx = context;
            this.label = label == null ? "" : label;
            float density = context.getResources().getDisplayMetrics().density;
            paint.setTextSize(Math.round(16f * context.getResources().getDisplayMetrics().scaledDensity));
            paint.setColor(0xFFE9EEF3);
            this.width = Math.max((int) (140 * density), (int) paint.measureText(this.label) + (int) (32 * density));
            this.height = (int) (46 * density);
        }

        @Override
        public void onProvideShadowMetrics(Point shadowSize, Point touchPoint) {
            shadowSize.set(width, height);
            touchPoint.set(width / 2, height / 2);
        }

        @Override
        public void onDrawShadow(Canvas canvas) {
            float density = ctx.getResources().getDisplayMetrics().density;
            RectF r = new RectF(0, 0, width, height);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xE6222A35);
            canvas.drawRoundRect(r, 12 * density, 12 * density, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * density);
            paint.setColor(0xFF4CAF50);
            canvas.drawRoundRect(r, 12 * density, 12 * density, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFE9EEF3);
            canvas.drawText(label, 14 * density,
                    height / 2f - (paint.ascent() + paint.descent()) / 2f, paint);
        }
    }
}
