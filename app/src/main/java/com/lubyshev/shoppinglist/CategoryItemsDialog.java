package com.lubyshev.shoppinglist;

import android.app.Activity;
import android.app.Dialog;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Список продуктов категории — открывается шестерёнкой в строке категории.
 *
 * Здесь живут обе операции, которых в основном списке больше нет:
 * переименование пункта и его удаление (с подтверждением, чтобы было видно,
 * что именно удаляется). После правки список перерисовывается.
 *
 * «+» в строке категории остаётся отдельной кнопкой и добавляет продукт —
 * нажатия «+» и шестерёнки не пересекаются.
 */
public final class CategoryItemsDialog {

    private final Activity ctx;
    private final Repo repo;
    private final long categoryId;
    private final Runnable onChanged;

    private Dialog dialog;
    private LinearLayout itemsBox;
    private TextView emptyView;

    private CategoryItemsDialog(Activity ctx, Repo repo, long categoryId, Runnable onChanged) {
        this.ctx = ctx;
        this.repo = repo;
        this.categoryId = categoryId;
        this.onChanged = onChanged;
    }

    /** Открывает список продуктов категории. */
    public static void show(Activity ctx, Repo repo, long categoryId, Runnable onChanged) {
        new CategoryItemsDialog(ctx, repo, categoryId, onChanged).present();
    }

    private void present() {
        Category cat = repo.category(categoryId);
        if (cat == null) {
            // Категорию успели удалить, пока открывали окно — показывать нечего.
            onChanged.run();
            return;
        }

        View v = ctx.getLayoutInflater().inflate(R.layout.dialog_category_items, null);
        Ui.hideScrollbars(v.findViewById(R.id.items_scroll));
        itemsBox = (LinearLayout) v.findViewById(R.id.items_box);
        emptyView = (TextView) v.findViewById(R.id.items_empty);

        // Список занимает большую часть окна, остальное — заголовок и кнопки.
        ScrollView scroll = (ScrollView) v.findViewById(R.id.items_scroll);
        android.widget.LinearLayout.LayoutParams slp =
                (android.widget.LinearLayout.LayoutParams) scroll.getLayoutParams();
        slp.height = (int) (ctx.getResources().getDisplayMetrics().heightPixels * 0.62f);
        scroll.setLayoutParams(slp);

        int margin = ctx.getResources().getDimensionPixelSize(R.dimen.dialog_window_margin);
        int height = ctx.getResources().getDisplayMetrics().heightPixels - 2 * margin;

        dialog = AppDialog.shutter(ctx, cat.name, v, height, null, null,
                ctx.getString(R.string.close), null);
        refresh();
    }

    /** Перерисовывает список продуктов категории. */
    private void refresh() {
        if (itemsBox == null) {
            return;
        }
        itemsBox.removeAllViews();
        List<Item> items = repo.itemsOfCategory(categoryId);
        if (emptyView != null) {
            emptyView.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        }
        LayoutInflater inflater = LayoutInflater.from(ctx);
        for (final Item it : items) {
            View row = inflater.inflate(R.layout.dialog_item_row, itemsBox, false);
            TextView name = (TextView) row.findViewById(R.id.item_name);
            ImageView state = (ImageView) row.findViewById(R.id.item_state);
            ImageView rename = (ImageView) row.findViewById(R.id.item_rename);
            ImageView del = (ImageView) row.findViewById(R.id.item_delete);

            name.setText(it.name);
            state.setImageResource(it.done ? R.drawable.cb_on : R.drawable.cb_off);
            name.setOnClickListener(x -> renameItem(it));
            rename.setOnClickListener(x -> renameItem(it));
            del.setOnClickListener(x -> confirmDelete(it));
            itemsBox.addView(row);
        }
    }

    /** Переименование пункта: то же название, другой текст. */
    private void renameItem(final Item it) {
        Ui.input(ctx, ctx.getString(R.string.rename_item), it.name, value -> {
            repo.updateItem(it.id, value, it.categoryId);
            refresh();
            onChanged.run();
        });
    }

    /** Удаление пункта — только после подтверждения: видно, что именно удаляется. */
    private void confirmDelete(final Item it) {
        AppDialog.message(ctx, null, ctx.getString(R.string.confirm_delete_item, it.name),
                ctx.getString(R.string.delete), new Runnable() {
                    @Override
                    public void run() {
                        repo.deleteItem(it.id);
                        refresh();
                        onChanged.run();
                    }
                });
    }
}
