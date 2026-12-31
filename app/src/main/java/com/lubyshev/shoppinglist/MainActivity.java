package com.lubyshev.shoppinglist;

import android.app.Activity;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;

import java.util.List;

/** Главный экран: список покупок по категориям. */
public class MainActivity extends Activity implements ListAdapter.Callback {

    private Repo repo;
    private DbHelper dbHelper;
    private ListAdapter adapter;
    private TextView titleView;
    private CardShots cardShots;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        dbHelper = new DbHelper(this);
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        repo = new Repo(new AndroidDb(db));
        repo.seedDefaults();

        setContentView(R.layout.activity_main);
        titleView = (TextView) findViewById(R.id.title);
        SwipeListView list = (SwipeListView) findViewById(R.id.list);
        // Полосы прокрутки у списка нет: серую линию сбоку убрали.
        Ui.hideScrollbars(list);

        // Кнопка «+» в шапке создаёт категорию.
        findViewById(R.id.btn_add).setOnClickListener(v -> CategoryDialogs.create(this, repo, this::refresh));

        // Раздел «Скриншоты карт» — шторка поверх списка.
        cardShots = new CardShots(this, repo);
        findViewById(R.id.card_shots_btn).setOnClickListener(v -> cardShots.show());

        adapter = new ListAdapter(this, this);
        list.setAdapter(adapter);

        // Свайп по строке: отметка выполнения без прицеливания в чекбокс.
        // Правило выбора строки: END_ROW — под свайп попадает строка, на которой
        // палец оказался в момент засчитывания (пользователь просил именно это:
        // жест может начинаться ниже строки и заканчиваться на строке выше).
        // Переключатель простой: SwipeRules.ROW_START — строка в начале жеста.
        SwipeController swipe = new SwipeController(list, adapter, repo, this::refresh,
                SwipeRules.ROW_END);
        list.setSwipeController(swipe);

        // Перетаскивание: пункт в другую категорию, перестановка категорий.
        // Начало перетаскивания отменяет свайп: жест остаётся перетаскиванием.
        DragController drag = new DragController(list, adapter, repo, this::refresh, swipe);
        list.setOnItemLongClickListener(drag);
        list.setOnDragListener(drag);

        refresh();
    }

    private void refresh() {
        List<Row> rows = RowBuilder.build(repo.categories(), repo.allItems());
        adapter.setRows(rows);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == CardShots.REQUEST_PICK) {
            cardShots.onPickResult(resultCode, data);
        }
    }

    @Override
    public void onItemToggle(long itemId, boolean done) {
        repo.setDone(itemId, done);
        refresh();
    }

    @Override
    public void onItemOpen(long itemId) {
        AddItemDialog.showEdit(this, repo, itemId, this::refresh);
    }

    @Override
    public void onCategoryOpen(long categoryId) {
        Category cat = repo.category(categoryId);
        if (cat != null) {
            CategoryDialogs.categoryOptions(this, repo, cat, this::refresh);
        }
    }

    @Override
    public void onCategoryAdd(long categoryId) {
        // Продукт сразу в этой категории: диалог создания с предвыбранной категорией.
        AddItemDialog.showNew(this, repo, categoryId, this::refresh);
    }

    @Override
    public void onCategoryToggle(long categoryId, boolean done) {
        repo.setCategoryDone(categoryId, done);
        refresh();
    }

}
