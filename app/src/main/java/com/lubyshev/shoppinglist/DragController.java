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
 *  - продукт можно переставить внутри своей категории: место вставки видно
 *    по линии у целевого пункта (выше середины строки — перед ним, ниже — после);
 *  - продукт можно перенести в другую категорию: drop над строкой категории или
 *    над продуктом другой категории;
 *  - категорию можно переставить, порядок сохраняется в базе.
 *
 * Вложенности нет: продукт не может стать дочерним элементом другого продукта.
 * Drop над продуктом другой категории переносит в его категорию, drop в пустое
 * место или в блок «N выполнено» ничего не меняет. В блоке «N выполнено»
 * переупорядочивание не нужно: там порядок не важен.
 *
 * Только штатные API: startDrag + DragShadowBuilder + OnDragListener + OnItemLongClickListener.
 */
public class DragController implements View.OnDragListener, AdapterView.OnItemLongClickListener {

    private static final String MIME = "application/vnd.shoppinglist.row";
    private static final String ITEM_PREFIX = "i:";
    private static final String CATEGORY_PREFIX = "c:";

    private final ListView list;
    private final ListAdapter adapter;
    private final Repo repo;
    private final Runnable onChanged;

    /** Контроллер свайпа (может быть null): свайп и перетаскивание не мешают друг другу. */
    private final SwipeController swipe;

    /** Что тащат в этот момент (строка-источник); null — жест не наш. */
    private Row dragSource;

    public DragController(ListView list, ListAdapter adapter, Repo repo, Runnable onChanged) {
        this(list, adapter, repo, onChanged, null);
    }

    public DragController(ListView list, ListAdapter adapter, Repo repo, Runnable onChanged,
                          SwipeController swipe) {
        this.list = list;
        this.adapter = adapter;
        this.repo = repo;
        this.onChanged = onChanged;
        this.swipe = swipe;
    }

    // ------------------------------------------------------------- начало жеста

    @Override
    public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
        Row row = adapter.rowAt(position);
        if (row == null) {
            return false;
        }
        if (swipe != null && swipe.blocksLongPress()) {
            // Палец уже пошёл вбок (свайп) — перетаскивание не начинается.
            // Возвращаем true: жест обработан свайпом, иначе список остаётся
            // в зависшем состоянии и следующий тап по строке не сработает.
            return true;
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
            // row передаётся как local state: источник жеста известен без обращения к базе
            boolean started = view.startDrag(data, shadow, row, 0);
            if (started && swipe != null) {
                // Началось перетаскивание: свайп по этой строке отменяется.
                swipe.cancelGesture();
            }
            return started;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // --------------------------------------------------------------- приём жеста

    @Override
    public boolean onDrag(View v, DragEvent event) {
        switch (event.getAction()) {
            case DragEvent.ACTION_DRAG_STARTED:
                dragSource = event.getLocalState() instanceof Row ? (Row) event.getLocalState() : null;
                return event.getClipDescription() != null
                        && event.getClipDescription().hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN);
            case DragEvent.ACTION_DRAG_ENTERED:
            case DragEvent.ACTION_DRAG_LOCATION:
                highlightAt(event);
                return true;
            case DragEvent.ACTION_DRAG_EXITED:
            case DragEvent.ACTION_DRAG_ENDED:
                clearMarks();
                if (event.getAction() == DragEvent.ACTION_DRAG_ENDED) {
                    dragSource = null;
                }
                return true;
            case DragEvent.ACTION_DROP:
                Row target = rowAt(event.getX(), event.getY());
                clearMarks();
                if (target != null && event.getClipData() != null) {
                    drop(target, event.getX(), event.getY(), event.getClipData());
                }
                return true;
            default:
                return false;
        }
    }

    /**
     * Подсветка под пальцем: перестановка внутри категории — линия места вставки,
     * перенос в другую категорию — зелёная полоска у строки-цели.
     */
    private void highlightAt(DragEvent event) {
        View child = childAt(event.getX(), event.getY());
        Row target = child == null ? null : rowFor(child);
        Row source = sourceOf(event);

        if (source != null && source.type == Row.ITEM
                && ReorderRules.isReorderTarget(target, source.categoryId, source.id)) {
            boolean before = ReorderRules.insertBefore(event.getY(), child.getTop(), child.getBottom());
            adapter.setHighlight(-1L);
            adapter.setInsertMark(target.id, before);
            return;
        }
        adapter.setInsertMark(-1L, true);
        if (target != null && (target.type == Row.CATEGORY || target.type == Row.ITEM)) {
            adapter.setHighlight(target.id);
        } else {
            adapter.setHighlight(-1L);
        }
    }

    private void clearMarks() {
        adapter.setInsertMark(-1L, true);
        adapter.setHighlight(-1L);
    }

    /** Строка-источник жеста: из local state или из данных перетаскивания. */
    private Row sourceOf(DragEvent event) {
        if (dragSource == null) {
            dragSource = buildSource(payloadOf(event.getClipData()));
        }
        return dragSource;
    }

    private Row buildSource(String payload) {
        if (payload == null) {
            return null;
        }
        if (payload.startsWith(ITEM_PREFIX)) {
            long itemId = Long.parseLong(payload.substring(ITEM_PREFIX.length()));
            Item it = repo.item(itemId);
            if (it == null) {
                return null;
            }
            Row r = new Row();
            r.type = Row.ITEM;
            r.id = itemId;
            r.categoryId = it.categoryId;
            r.title = it.name;
            return r;
        }
        if (payload.startsWith(CATEGORY_PREFIX)) {
            long categoryId = Long.parseLong(payload.substring(CATEGORY_PREFIX.length()));
            Category c = repo.category(categoryId);
            if (c == null) {
                return null;
            }
            Row r = new Row();
            r.type = Row.CATEGORY;
            r.id = categoryId;
            r.categoryId = categoryId;
            r.title = c.name;
            return r;
        }
        return null;
    }

    private static String payloadOf(ClipData clip) {
        if (clip == null || clip.getItemCount() == 0) {
            return null;
        }
        CharSequence text = clip.getItemAt(0) != null ? clip.getItemAt(0).getText() : null;
        return text == null ? null : text.toString();
    }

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

    private Row rowFor(View child) {
        int index = list.indexOfChild(child);
        if (index < 0) {
            return null;
        }
        return adapter.rowAt(list.getFirstVisiblePosition() + index);
    }

    /** Строка под пальцем: позиция адаптера по координатам вью списка. */
    private Row rowAt(float x, float y) {
        View child = childAt(x, y);
        return child == null ? null : rowFor(child);
    }

    // ------------------------------------------------------------------- drop

    private void drop(Row target, float x, float y, ClipData clip) {
        String payload = payloadOf(clip);
        if (payload == null) {
            return;
        }

        if (payload.startsWith(ITEM_PREFIX)) {
            long itemId = Long.parseLong(payload.substring(ITEM_PREFIX.length()));
            Item dragged = repo.item(itemId);
            long from = dragged == null ? 0L : dragged.categoryId;

            // 1. Перестановка внутри своей категории: палец в верхней половине
            //    строки цели — перед ним, в нижней — после (в том числе в конец).
            if (ReorderRules.isReorderTarget(target, from, itemId)) {
                View child = childAt(x, y);
                boolean before = child != null
                        && ReorderRules.insertBefore(y, child.getTop(), child.getBottom());
                if (repo.moveItemWithinCategory(itemId, target.id, before)) {
                    onChanged.run();
                }
                return;
            }

            // 2. Над категорией — переезд в неё; над продуктом другой категории —
            //    переезд в категорию этого продукта. Вложенность невозможна.
            long to = DragRules.targetCategory(target, from);
            if (to > 0 && repo.moveItemToCategory(itemId, to)) {
                onChanged.run();
            }
            // над продуктом другой категории не своей — ничего не меняем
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
