package com.lubyshev.shoppinglist;

import android.app.Activity;
import android.app.Dialog;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

/**
 * Диалог добавления/изменения пункта: только название.
 *
 * Категория не выбирается — при создании она берётся из строки категории,
 * где нажали «+», при редактировании остаётся прежней. Перенести продукт
 * в другую категорию можно перетаскиванием.
 */
public class AddItemDialog {

    private final Activity ctx;
    private final Repo repo;
    /** id редактируемого пункта; null — создаётся новый. */
    private final Long editId;
    /** категория нового пункта (при создании). */
    private final long categoryId;
    private final Runnable onChanged;

    private Dialog dialog;
    private EditText nameField;
    private long selectedCategory;

    private AddItemDialog(Activity ctx, Repo repo, Long editId, long categoryId, Runnable onChanged) {
        this.ctx = ctx;
        this.repo = repo;
        this.editId = editId;
        this.categoryId = categoryId;
        this.onChanged = onChanged;
    }

    /** Создание пункта сразу в указанной категории (кнопка «+» в строке категории). */
    public static void showNew(Activity ctx, Repo repo, long categoryId, Runnable onChanged) {
        new AddItemDialog(ctx, repo, null, categoryId, onChanged).present();
    }

    /** Редактирование пункта: категория остаётся прежней. */
    public static void showEdit(Activity ctx, Repo repo, long itemId, Runnable onChanged) {
        new AddItemDialog(ctx, repo, Long.valueOf(itemId), -1L, onChanged).present();
    }

    private void present() {
        final boolean editing = editId != null;
        final Item item = editing ? repo.item(editId) : null;
        if (editing && item == null) {
            // Пункт успели удалить, пока открывали диалог — показывать нечего.
            Toast.makeText(ctx, R.string.err_item_missing, Toast.LENGTH_SHORT).show();
            onChanged.run();
            return;
        }

        View v = ctx.getLayoutInflater().inflate(R.layout.dialog_add, null);
        Ui.hideScrollbars(v);
        nameField = (EditText) v.findViewById(R.id.name);

        if (item != null) {
            selectedCategory = item.categoryId;
            nameField.setText(item.name);
        } else {
            selectedCategory = categoryId;
        }

        dialog = AppDialog.custom(ctx,
                ctx.getString(editing ? R.string.edit_item : R.string.add_item),
                v,
                ctx.getString(editing ? R.string.save : R.string.add),
                new Runnable() {
                    @Override
                    public void run() {
                        onSave();
                    }
                },
                ctx.getString(R.string.cancel), null,
                editing ? ctx.getString(R.string.delete) : null,
                editing ? new Runnable() {
                    @Override
                    public void run() {
                        repo.deleteItem(editId);
                        onChanged.run();
                    }
                } : null);
    }

    private void onSave() {
        String n = nameField.getText().toString().trim();
        if (n.isEmpty()) {
            Toast.makeText(ctx, R.string.err_name, Toast.LENGTH_SHORT).show();
            return;
        }
        if (selectedCategory <= 0) {
            Toast.makeText(ctx, R.string.err_no_category, Toast.LENGTH_SHORT).show();
            return;
        }
        if (editId != null) {
            repo.updateItem(editId, n, selectedCategory);
        } else {
            repo.addItem(n, selectedCategory);
        }

        dialog.dismiss();
        onChanged.run();
    }
}
