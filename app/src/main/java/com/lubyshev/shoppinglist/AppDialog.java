package com.lubyshev.shoppinglist;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Единое окно приложения.
 *
 * Все окна приложения (меню категории, ввод названия, подтверждение удаления,
 * диалог продукта) рисуются этой рамочкой: одинаковые поля слева и справа,
 * заголовок, содержимое и кнопки на одной вертикали, скруглённый фон без
 * «хвостов» — кнопки и заголовок лежат внутри фрейма и не вылезают за скругление.
 */
public final class AppDialog {

    private AppDialog() {
    }

    public interface ItemCallback {
        void onItem(int index);
    }

    public interface TextCallback {
        void onText(String value);
    }

    /** Окно со списком пунктов (меню категории). */
    public static Dialog list(Context ctx, String title, String[] items, ItemCallback onItem) {
        final Dialog d = base(ctx, title);
        LinearLayout content = content(d);
        for (int i = 0; i < items.length; i++) {
            final int index = i;
            TextView row = (TextView) LayoutInflater.from(ctx).inflate(R.layout.dialog_row, content, false);
            row.setText(items[i]);
            row.setOnClickListener(v -> {
                d.dismiss();
                onItem.onItem(index);
            });
            content.addView(row);
        }
        button(d, ctx.getString(R.string.cancel), null, false, true);
        d.show();
        return d;
    }

    /** Окно ввода текста (создание и переименование категории). */
    public static Dialog input(Context ctx, String title, String initial, TextCallback onText) {
        final Dialog d = base(ctx, title);
        LinearLayout content = content(d);
        final EditText et = new EditText(ctx);
        et.setSingleLine(true);
        et.setText(initial == null ? "" : initial);
        et.setSelection(et.getText().length());
        int pad = ctx.getResources().getDimensionPixelSize(R.dimen.dialog_input_pad);
        et.setPadding(pad, pad / 2, pad, pad / 2);
        et.setTextColor(ctx.getResources().getColor(R.color.text));
        et.setHintTextColor(ctx.getResources().getColor(R.color.text_faint));
        content.addView(et, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        button(d, ctx.getString(R.string.cancel), null, false, true);
        final TextView ok = button(d, ctx.getString(R.string.ok), null, false, false);
        d.setOnShowListener(x -> ok.setOnClickListener(v -> {
            String value = et.getText().toString().trim();
            if (value.isEmpty()) {
                Toast.makeText(ctx, R.string.err_name, Toast.LENGTH_SHORT).show();
                return;
            }
            onText.onText(value);
            d.dismiss();
        }));
        d.show();
        return d;
    }

    /** Окно с сообщением и двумя кнопками (подтверждение удаления). */
    public static Dialog message(Context ctx, String title, String message, String positive, Runnable onOk) {
        final Dialog d = base(ctx, title);
        LinearLayout content = content(d);
        TextView tv = new TextView(ctx);
        tv.setText(message);
        tv.setTextSize(16f);
        tv.setTextColor(ctx.getResources().getColor(R.color.text_dim));
        content.addView(tv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        button(d, ctx.getString(R.string.cancel), null, false, true);
        button(d, positive, onOk, false, true);
        d.show();
        return d;
    }

    /** Окно с произвольным содержимым (диалог продукта). */
    public static Dialog custom(Context ctx, String title, View contentView, String positive, Runnable onPositive,
                               String negative, Runnable onNegative, String neutral, Runnable onNeutral) {
        final Dialog d = base(ctx, title);
        if (contentView != null) {
            content(d).addView(contentView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (neutral != null) {
            button(d, neutral, onNeutral, true, true);
        }
        if (negative != null) {
            button(d, negative, onNegative, false, true);
        }
        if (positive != null) {
            // положительная кнопка не закрывает окно сама: это решает вызывающий (валидация)
            button(d, positive, onPositive, false, false);
        }
        d.show();
        return d;
    }

    /**
     * Окно-«шторка»: та же собственная рамочка, но высотой во весь экран.
     * Содержимое — список снимков. Положительная кнопка не закрывает окно:
     * снимков можно добавить несколько подряд.
     */
    public static Dialog shutter(Context ctx, String title, View contentView, int heightPx,
                                 String positive, Runnable onPositive,
                                 String negative, Runnable onNegative) {
        final Dialog d = base(ctx, title, heightPx);
        if (contentView != null) {
            content(d).addView(contentView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (negative != null) {
            button(d, negative, onNegative, false, true);
        }
        if (positive != null) {
            button(d, positive, onPositive, false, false);
        }
        d.show();
        return d;
    }

    /** Окно на весь экран с прозрачным фоном — просмотр снимка. */
    public static Dialog fullscreen(Context ctx, View contentView) {
        final Dialog d = new Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(contentView);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        d.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface dlg) {
                Window win = d.getWindow();
                if (win != null) {
                    win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                }
            }
        });
        d.show();
        return d;
    }

    // ------------------------------------------------------------------ детали

    private static Dialog base(Context ctx, String title) {
        return base(ctx, title, WindowManager.LayoutParams.WRAP_CONTENT);
    }

    /** Окно заданной высоты — шторка во весь экран. */
    private static Dialog base(Context ctx, String title, int height) {
        Dialog d = new Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(R.layout.dialog_frame);
        TextView t = (TextView) d.findViewById(R.id.dialog_title);
        if (title == null || title.isEmpty()) {
            t.setVisibility(View.GONE);
            content(d).setPadding(0, 0, 0, 0);
        } else {
            t.setText(title);
        }
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            // одинаковая ширина всех окон: поля до краёв экрана 24dp с каждой стороны
            int margin = ctx.getResources().getDimensionPixelSize(R.dimen.dialog_window_margin);
            int width = ctx.getResources().getDisplayMetrics().widthPixels - 2 * margin;
            w.setLayout(width, height);
        }
        return d;
    }

    private static LinearLayout content(Dialog d) {
        return (LinearLayout) d.findViewById(R.id.dialog_content);
    }

    /** Кнопка окна: слева — нейтральная, справа — отрицательная и положительная. */
    private static TextView button(Dialog d, String label, Runnable action, boolean left, boolean closeAfter) {
        Context ctx = d.getContext();
        LinearLayout bar = (LinearLayout) d.findViewById(R.id.dialog_buttons);
        TextView b = new TextView(ctx);
        b.setText(label);
        b.setTextSize(14f);
        b.setAllCaps(true);
        b.setTextColor(ctx.getResources().getColor(R.color.accent));
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(ctx.getResources().getDimensionPixelSize(R.dimen.dialog_button_height));
        int gap = ctx.getResources().getDimensionPixelSize(R.dimen.dialog_button_gap);
        int pad = ctx.getResources().getDimensionPixelSize(R.dimen.dialog_button_pad);
        b.setPadding(pad, 0, pad, 0);
        b.setClickable(true);
        b.setFocusable(true);
        b.setBackgroundResource(android.R.drawable.list_selector_background);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        // зазор только между кнопками: первая начинается на общей левой вертикали
        if (bar.getChildCount() > 0) {
            lp.leftMargin = gap;
        }
        if (left) {
            lp.weight = 1f;
            b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        }
        b.setLayoutParams(lp);
        bar.addView(b);

        b.setOnClickListener(v -> {
            if (action != null) {
                action.run();
            }
            if (closeAfter) {
                d.dismiss();
            }
        });
        return b;
    }
}
