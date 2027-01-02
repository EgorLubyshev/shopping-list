package com.lubyshev.shoppinglist;

import android.app.Activity;
import android.app.Dialog;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

/**
 * Диалог создания пункта: только название.
 *
 * Категория не выбирается — она берётся из строки категории, где нажали «+».
 * Переименование и удаление готового пункта живут не здесь, а в списке под
 * шестерёнкой у категории: в основном списке этих операций больше нет.
 */
public class AddItemDialog {

    private final Activity ctx;
    private final Repo repo;
    /** категория нового пункта. */
    private final long categoryId;
    private final Runnable onChanged;

    private Dialog dialog;
    private EditText nameField;

    private AddItemDialog(Activity ctx, Repo repo, long categoryId, Runnable onChanged) {
        this.ctx = ctx;
        this.repo = repo;
        this.categoryId = categoryId;
        this.onChanged = onChanged;
    }

    /** Создание пункта сразу в указанной категории (кнопка «+» в строке категории). */
    public static void showNew(Activity ctx, Repo repo, long categoryId, Runnable onChanged) {
        new AddItemDialog(ctx, repo, categoryId, onChanged).present();
    }

    private void present() {
        View v = ctx.getLayoutInflater().inflate(R.layout.dialog_add, null);
        Ui.hideScrollbars(v);
        nameField = (EditText) v.findViewById(R.id.name);

        dialog = AppDialog.custom(ctx,
                ctx.getString(R.string.add_item),
                v,
                ctx.getString(R.string.add),
                new Runnable() {
                    @Override
                    public void run() {
                        onSave();
                    }
                },
                ctx.getString(R.string.cancel), null,
                null, null);
    }

    private void onSave() {
        String n = nameField.getText().toString().trim();
        if (n.isEmpty()) {
            Toast.makeText(ctx, R.string.err_name, Toast.LENGTH_SHORT).show();
            return;
        }
        if (categoryId <= 0) {
            Toast.makeText(ctx, R.string.err_no_category, Toast.LENGTH_SHORT).show();
            return;
        }
        repo.addItem(n, categoryId);
        dialog.dismiss();
        onChanged.run();
    }
}
