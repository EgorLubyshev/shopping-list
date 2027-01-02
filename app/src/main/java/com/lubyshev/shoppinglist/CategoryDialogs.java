package com.lubyshev.shoppinglist;

import android.app.Activity;
import android.widget.Toast;

/** Создание, переименование и удаление категорий прямо в приложении. */
public final class CategoryDialogs {

    private CategoryDialogs() {
    }

    /**
     * Меню категории: переименовать, удалить.
     *
     * Пункта «Отмена» в списке нет: окно закрывает кнопка «ОТМЕНА» внизу,
     * её добавляет общий механизм AppDialog.list. Дублировать её строкой
     * в списке было бессмысленно — такая строка ничего не делала.
     */
    public static void categoryOptions(final Activity ctx, final Repo repo, final Category cat, final Runnable onChanged) {
        final String[] opts = {
                ctx.getString(R.string.rename),
                ctx.getString(R.string.delete)
        };
        AppDialog.list(ctx, cat.name, opts, new AppDialog.ItemCallback() {
            @Override
            public void onItem(int index) {
                if (index == 0) {
                    rename(ctx, repo, cat, onChanged);
                } else if (index == 1) {
                    delete(ctx, repo, cat, onChanged);
                }
            }
        });
    }

    public static void rename(final Activity ctx, final Repo repo, final Category cat, final Runnable onChanged) {
        Ui.input(ctx, ctx.getString(R.string.category_name), cat.name, value -> {
            if (!repo.renameCategory(cat.id, value)) {
                Toast.makeText(ctx, ctx.getString(R.string.err_category_exists), Toast.LENGTH_SHORT).show();
                return;
            }
            onChanged.run();
        });
    }

    public static void delete(final Activity ctx, final Repo repo, final Category cat, final Runnable onChanged) {
        AppDialog.message(ctx, null, ctx.getString(R.string.confirm_delete_category, cat.name),
                ctx.getString(R.string.delete), () -> {
                    repo.deleteCategory(cat.id);
                    onChanged.run();
                });
    }

    /** Создание категории с нуля — из кнопки «+» в шапке. */
    public static void create(final Activity ctx, final Repo repo, final Runnable onChanged) {
        Ui.input(ctx, ctx.getString(R.string.category_name), "", value -> {
            repo.addCategory(value);
            onChanged.run();
        });
    }
}
