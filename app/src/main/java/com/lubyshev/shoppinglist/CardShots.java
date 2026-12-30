package com.lubyshev.shoppinglist;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Раздел «Скриншоты карт» — шторка поверх списка на общей рамочке приложения.
 *
 * Где хранятся снимки: выбранный через системный выбор файла снимок копируется
 * потоком из Uri в приватное хранилище приложения (files/card_shots), а в базе
 * (таблица card_shots) хранится имя файла и дата. Ни одного разрешения у apk
 * для этого не нужно: файл выбирает сам пользователь через системный диалог.
 */
public final class CardShots {

    /** Код запроса выбора файла. */
    public static final int REQUEST_PICK = 4101;

    private static final String DIR = "card_shots";
    private static final int THUMB = 160;

    private final Activity ctx;
    private final Repo repo;

    private Dialog dialog;
    private LinearLayout itemsBox;
    private TextView emptyView;

    public CardShots(Activity ctx, Repo repo) {
        this.ctx = ctx;
        this.repo = repo;
    }

    /** Открывает раздел со снимками. */
    public void show() {
        View v = ctx.getLayoutInflater().inflate(R.layout.dialog_card_shots, null);
        Ui.hideScrollbars(v.findViewById(R.id.card_shots_scroll));
        itemsBox = (LinearLayout) v.findViewById(R.id.card_shots_items);
        emptyView = (TextView) v.findViewById(R.id.card_shots_empty);

        int margin = ctx.getResources().getDimensionPixelSize(R.dimen.dialog_window_margin);
        int height = ctx.getResources().getDisplayMetrics().heightPixels - 2 * margin;

        dialog = AppDialog.shutter(ctx, ctx.getString(R.string.card_shots_title), v, height,
                ctx.getString(R.string.card_shots_add), new Runnable() {
                    @Override
                    public void run() {
                        pick();
                    }
                },
                ctx.getString(R.string.close), null);
        refresh();
    }

    /** Перерисовывает список снимков (новые сверху). */
    private void refresh() {
        if (itemsBox == null) {
            return;
        }
        itemsBox.removeAllViews();
        List<CardShot> shots = repo.cardShots();
        if (emptyView != null) {
            emptyView.setVisibility(shots.isEmpty() ? View.VISIBLE : View.GONE);
        }
        LayoutInflater inflater = LayoutInflater.from(ctx);
        for (final CardShot shot : shots) {
            View row = inflater.inflate(R.layout.dialog_card_shot_row, itemsBox, false);
            ImageView thumb = (ImageView) row.findViewById(R.id.shot_thumb);
            TextView date = (TextView) row.findViewById(R.id.shot_date);
            TextView name = (TextView) row.findViewById(R.id.shot_name);
            TextView del = (TextView) row.findViewById(R.id.shot_delete);

            date.setText(dateText(shot.createdAt));
            if (name != null) {
                name.setText(prettyName(shot.file));
            }
            thumb.setImageBitmap(decode(fileOf(shot), THUMB));
            thumb.setOnClickListener(x -> open(shot));
            date.setOnClickListener(x -> open(shot));
            del.setOnClickListener(x -> remove(shot));
            itemsBox.addView(row);
        }
    }

    // ---------------------------------------------------------------- выбор файла

    /** Системный выбор картинки: ACTION_OPEN_DOCUMENT, при отсутствии — ACTION_GET_CONTENT. */
    private void pick() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            ctx.startActivityForResult(intent, REQUEST_PICK);
            return;
        } catch (ActivityNotFoundException e) {
            // у части прошивок выбор документа не реализован — пробуем общий выбор файла
        }
        Intent alt = new Intent(Intent.ACTION_GET_CONTENT);
        alt.addCategory(Intent.CATEGORY_OPENABLE);
        alt.setType("image/*");
        alt.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            ctx.startActivityForResult(alt, REQUEST_PICK);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(ctx, R.string.card_shots_pick_error, Toast.LENGTH_SHORT).show();
        }
    }

    /** Результат выбора файла: копируем снимок внутрь приложения. */
    public void onPickResult(int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (importFrom(data.getData())) {
            refresh();
            Toast.makeText(ctx, R.string.card_shots_saved, Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(ctx, R.string.card_shots_save_error, Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Копирует выбранный файл в приватное хранилище приложения.
     * Поток читается прямо из Uri — никаких прав до чужих файлов не нужно.
     */
    private boolean importFrom(Uri uri) {
        File dir = new File(ctx.getFilesDir(), DIR);
        if (!dir.exists() && !dir.mkdirs()) {
            return false;
        }
        String safe = displayName(uri).replaceAll("[^A-Za-z0-9._-]", "_");
        if (safe.isEmpty() || "_".equals(safe)) {
            safe = "shot";
        }
        File out = new File(dir, System.currentTimeMillis() + "_" + safe);

        InputStream in = null;
        OutputStream os = null;
        try {
            in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) {
                return false;
            }
            os = new FileOutputStream(out);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n);
            }
            os.flush();
            close(os);
            os = null;
            close(in);
            in = null;
        } catch (IOException e) {
            close(in);
            close(os);
            out.delete();
            return false;
        } catch (SecurityException e) {
            close(in);
            close(os);
            out.delete();
            return false;
        }
        if (out.length() == 0L) {
            out.delete();
            return false;
        }
        repo.addCardShot(out.getName());
        return true;
    }

    /** Имя выбранного файла (для показа в списке). */
    private String displayName(Uri uri) {
        String name = null;
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(uri,
                    new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) {
                name = c.getString(0);
            }
        } catch (Exception e) {
            name = null;
        } finally {
            if (c != null) {
                c.close();
            }
        }
        if (name == null || name.trim().isEmpty()) {
            name = uri.getLastPathSegment();
        }
        if (name == null || name.trim().isEmpty()) {
            name = "shot";
        }
        return name.trim();
    }

    // ------------------------------------------------------------- просмотр и удаление

    /** Полноэкранный просмотр снимка. */
    private void open(CardShot shot) {
        View v = ctx.getLayoutInflater().inflate(R.layout.dialog_card_shot_view, null);
        ImageView img = (ImageView) v.findViewById(R.id.shot_view_image);
        TextView date = (TextView) v.findViewById(R.id.shot_view_date);
        TextView close = (TextView) v.findViewById(R.id.shot_view_close);
        date.setText(dateText(shot.createdAt));
        int screen = Math.max(ctx.getResources().getDisplayMetrics().widthPixels,
                ctx.getResources().getDisplayMetrics().heightPixels);
        Bitmap bmp = decode(fileOf(shot), screen);
        if (bmp != null) {
            img.setImageBitmap(bmp);
        }
        final Dialog viewer = AppDialog.fullscreen(ctx, v);
        close.setOnClickListener(x -> viewer.dismiss());
        img.setOnClickListener(x -> viewer.dismiss());
    }

    /** Удаляет снимок: строку в базе и файл. */
    private void remove(CardShot shot) {
        repo.deleteCardShot(shot.id);
        File f = fileOf(shot);
        if (f.exists()) {
            f.delete();
        }
        refresh();
    }

    // --------------------------------------------------------------------- детали

    private File fileOf(CardShot shot) {
        return new File(new File(ctx.getFilesDir(), DIR), shot.file);
    }

    private static void close(java.io.Closeable c) {
        if (c == null) {
            return;
        }
        try {
            c.close();
        } catch (IOException ignored) {
            // закрытие потока не должно ломать сохранение
        }
    }

    /** Загружает картинку с диска, уменьшая её до нужного размера. */
    private static Bitmap decode(File f, int maxSide) {
        if (f == null || !f.exists()) {
            return null;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
        int w = bounds.outWidth;
        int h = bounds.outHeight;
        if (w <= 0 || h <= 0) {
            return null;
        }
        int sample = 1;
        while (w / (sample * 2) >= maxSide && h / (sample * 2) >= maxSide) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
    }

    /** Имя файла без служебного префикса времени: «test_card.png». */
    private static String prettyName(String file) {
        if (file == null) {
            return "";
        }
        int i = file.indexOf('_');
        if (i > 0 && i < 20) {
            boolean digits = true;
            for (int k = 0; k < i; k++) {
                if (!Character.isDigit(file.charAt(k))) {
                    digits = false;
                    break;
                }
            }
            if (digits) {
                return file.substring(i + 1);
            }
        }
        return file;
    }

    private static String dateText(long millis) {
        return new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US).format(new Date(millis));
    }
}
