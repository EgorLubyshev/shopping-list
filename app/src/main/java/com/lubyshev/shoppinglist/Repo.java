package com.lubyshev.shoppinglist;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Вся работа со списком: категории, продукты в них, отметка «куплено».
 * Android-код сюда не заходит — только SQL через Db.
 *
 * Колонки qty/price/parent_id в таблице items и таблица products остаются
 * в базе (чтобы обновление поверх установленной версии ничего не ломало),
 * но новые значения в них не пишутся и не показываются.
 * Вложенности нет: продукт не может быть дочерним элементом другого продукта,
 * parent_id при обновлении базы обнуляется у всех старых продуктов.
 *
 * Порядок продуктов внутри категории задаёт столбец pos: нумерация отдельно
 * по каждой категории, начиная с 1. Новый продукт встаёт в конец своей
 * категории, при перестановке номера пересчитываются для всей категории.
 * Старый столбец position держится в том же значении (совместимость).
 */
public class Repo {

    private final Db db;

    public Repo(Db db) {
        this.db = db;
    }

    // ---------------------------------------------------------------- категории

    public List<Category> categories() {
        List<Map<String, Object>> rs = db.query(
                "SELECT id,name,position FROM categories ORDER BY position ASC, id ASC", null);
        List<Category> out = new ArrayList<Category>();
        for (Map<String, Object> r : rs) {
            Category c = new Category();
            c.id = Db.lng(r, "id");
            c.name = Db.str(r, "name");
            c.position = Db.num(r, "position");
            out.add(c);
        }
        return out;
    }

    public Category category(long id) {
        List<Map<String, Object>> rs = db.query(
                "SELECT id,name,position FROM categories WHERE id = ?", new Object[]{id});
        if (rs.isEmpty()) {
            return null;
        }
        Map<String, Object> r = rs.get(0);
        Category c = new Category();
        c.id = Db.lng(r, "id");
        c.name = Db.str(r, "name");
        c.position = Db.num(r, "position");
        return c;
    }

    /**
     * Поиск категории по имени без учёта регистра.
     * Сравнение идёт в Java: встроенный COLLATE NOCASE в SQLite не складывает кириллицу.
     */
    public long categoryIdByName(String name) {
        String clean = name == null ? "" : name.trim();
        for (Category c : categories()) {
            if (c.name.equalsIgnoreCase(clean)) {
                return c.id;
            }
        }
        return -1L;
    }

    public long addCategory(String name) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) {
            return -1L;
        }
        long existing = categoryIdByName(clean);
        if (existing > 0) {
            return existing;
        }
        Map<String, Object> v = new LinkedHashMap<String, Object>();
        v.put("name", clean);
        v.put("position", nextCategoryPosition());
        return db.insert("categories", v);
    }

    public boolean renameCategory(long id, String newName) {
        String clean = newName == null ? "" : newName.trim();
        if (clean.isEmpty()) {
            return false;
        }
        long other = categoryIdByName(clean);
        if (other > 0 && other != id) {
            return false;
        }
        Map<String, Object> v = new LinkedHashMap<String, Object>();
        v.put("name", clean);
        return db.update("categories", v, "id = ?", new Object[]{id}) > 0;
    }

    /** Удаляет категорию вместе со всеми её продуктами. */
    public boolean deleteCategory(long id) {
        db.begin();
        try {
            List<Long> ids = new ArrayList<Long>();
            for (Map<String, Object> r : db.query("SELECT id FROM items WHERE category_id = ?",
                    new Object[]{id})) {
                ids.add(Long.valueOf(Db.lng(r, "id")));
            }
            for (Long itemId : ids) {
                db.delete("items", "id = ?", new Object[]{itemId});
            }
            Map<String, Object> v = new LinkedHashMap<String, Object>();
            v.put("category_id", null);
            db.update("products", v, "category_id = ?", new Object[]{id});
            db.delete("categories", "id = ?", new Object[]{id});
            db.commit();
            return true;
        } catch (RuntimeException e) {
            db.rollback();
            throw e;
        }
    }

    private int nextCategoryPosition() {
        List<Map<String, Object>> rs = db.query("SELECT COALESCE(MAX(position),0) AS m FROM categories", null);
        return rs.isEmpty() ? 0 : Db.num(rs.get(0), "m") + 1;
    }

    // -------------------------------------------------------------------- пункты

    private static final String ITEM_COLS = "id,name,category_id,done,pos,position,created_at";

    private static final String ITEM_ORDER = " ORDER BY pos ASC, created_at ASC, id ASC";

    private static Item toItem(Map<String, Object> r) {
        Item it = new Item();
        it.id = Db.lng(r, "id");
        it.name = Db.str(r, "name");
        it.categoryId = Db.lng(r, "category_id");
        it.done = Db.num(r, "done") != 0;
        it.pos = Db.num(r, "pos");
        it.position = Db.num(r, "position");
        it.createdAt = Db.lng(r, "created_at");
        return it;
    }

    public List<Item> allItems() {
        return readItems("SELECT " + ITEM_COLS + " FROM items" + ITEM_ORDER);
    }

    public List<Item> pendingItems() {
        return readItems("SELECT " + ITEM_COLS + " FROM items WHERE done = 0" + ITEM_ORDER);
    }

    public List<Item> doneItems() {
        return readItems("SELECT " + ITEM_COLS + " FROM items WHERE done = 1" + ITEM_ORDER);
    }

    public List<Item> itemsOfCategory(long categoryId) {
        return readItems("SELECT " + ITEM_COLS + " FROM items WHERE category_id = ?" + ITEM_ORDER,
                new Object[]{categoryId});
    }

    public Item item(long id) {
        List<Item> list = readItems("SELECT " + ITEM_COLS + " FROM items WHERE id = ?", new Object[]{id});
        return list.isEmpty() ? null : list.get(0);
    }

    private List<Item> readItems(String sql) {
        return readItems(sql, null);
    }

    private List<Item> readItems(String sql, Object[] args) {
        List<Map<String, Object>> rs = db.query(sql, args);
        List<Item> out = new ArrayList<Item>();
        for (Map<String, Object> r : rs) {
            out.add(toItem(r));
        }
        return out;
    }

    /** Добавляет продукт в конец категории. */
    public long addItem(String name, long categoryId) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) {
            return -1L;
        }
        Map<String, Object> v = new LinkedHashMap<String, Object>();
        v.put("name", clean);
        v.put("category_id", categoryId);
        v.put("done", 0L);
        int pos = nextItemPosition(categoryId);
        v.put("pos", pos);
        v.put("position", pos);
        v.put("created_at", System.currentTimeMillis());
        return db.insert("items", v);
    }

    /** Переименовывает продукт (или меняет его категорию). */
    public boolean updateItem(long id, String name, long categoryId) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) {
            return false;
        }
        Map<String, Object> v = new LinkedHashMap<String, Object>();
        v.put("name", clean);
        v.put("category_id", categoryId);
        return db.update("items", v, "id = ?", new Object[]{id}) > 0;
    }

    /** Переносит продукт в конец другой категории. */
    public boolean moveItemToCategory(long itemId, long categoryId) {
        Item it = item(itemId);
        if (it == null || categoryId <= 0) {
            return false;
        }
        if (it.categoryId == categoryId) {
            return false; // уже в этой категории — ничего не меняем
        }
        db.begin();
        try {
            Map<String, Object> v = new LinkedHashMap<String, Object>();
            v.put("category_id", categoryId);
            int pos = maxPosition(categoryId) + 1;
            v.put("pos", pos);
            v.put("position", pos);
            db.update("items", v, "id = ?", new Object[]{itemId});
            // Номера затронутых категорий пересчитываются: в старой категории
            // пунктов стало меньше, в новой перенесённый пункт — последний.
            renumberCategory(it.categoryId);
            renumberCategory(categoryId);
            db.commit();
            return true;
        } catch (RuntimeException e) {
            db.rollback();
            throw e;
        }
    }

    /**
     * Переставляет продукт внутри своей категории.
     *
     * @param before true — продукт встаёт перед целевым, false — после него
     * @return true, если порядок изменился
     */
    public boolean moveItemWithinCategory(long itemId, long targetItemId, boolean before) {
        Item dragged = item(itemId);
        Item target = item(targetItemId);
        if (dragged == null || target == null) {
            return false;
        }
        if (dragged.id == target.id) {
            return false; // бросок на самого себя — ничего не меняем
        }
        if (dragged.categoryId != target.categoryId) {
            return false; // перестановка только внутри своей категории
        }
        List<Item> ordered = itemsOfCategory(dragged.categoryId);
        List<Long> ids = new ArrayList<Long>();
        for (Item it : ordered) {
            ids.add(Long.valueOf(it.id));
        }
        List<Long> newOrder = ReorderRules.reorder(ids, itemId, targetItemId, before);
        if (newOrder == null || newOrder.equals(ids)) {
            return false; // перестановка невозможна или порядок не меняется
        }
        db.begin();
        try {
            setOrder(newOrder);
            db.commit();
            return true;
        } catch (RuntimeException e) {
            db.rollback();
            throw e;
        }
    }

    /** Пересчитывает номера пунктов категории: 1, 2, 3... в текущем порядке. */
    public void renumberCategory(long categoryId) {
        List<Item> items = itemsOfCategory(categoryId);
        List<Long> ids = new ArrayList<Long>();
        for (Item it : items) {
            ids.add(Long.valueOf(it.id));
        }
        setOrder(ids);
    }

    /** Записывает номера 1..N в указанном порядке. */
    private void setOrder(List<Long> orderedIds) {
        for (int i = 0; i < orderedIds.size(); i++) {
            Map<String, Object> v = new LinkedHashMap<String, Object>();
            v.put("pos", i + 1);
            v.put("position", i + 1);
            db.update("items", v, "id = ?", new Object[]{orderedIds.get(i)});
        }
    }

    private int maxPosition(long categoryId) {
        List<Map<String, Object>> rs = db.query(
                "SELECT COALESCE(MAX(pos),0) AS m FROM items WHERE category_id = ?",
                new Object[]{categoryId});
        return rs.isEmpty() ? 0 : Db.num(rs.get(0), "m");
    }

    /** Сохраняет новый порядок категорий: position = индекс в переданном списке. */
    public void reorderCategories(List<Long> orderedIds) {
        if (orderedIds == null) {
            return;
        }
        for (int i = 0; i < orderedIds.size(); i++) {
            Map<String, Object> v = new LinkedHashMap<String, Object>();
            v.put("position", i);
            db.update("categories", v, "id = ?", new Object[]{orderedIds.get(i)});
        }
    }

    public boolean setDone(long id, boolean done) {
        Map<String, Object> v = new LinkedHashMap<String, Object>();
        v.put("done", done ? 1L : 0L);
        return db.update("items", v, "id = ?", new Object[]{id}) > 0;
    }

    /** Отмечает (или снимает) все продукты категории разом. */
    public int setCategoryDone(long categoryId, boolean done) {
        Map<String, Object> v = new LinkedHashMap<String, Object>();
        v.put("done", done ? 1L : 0L);
        return db.update("items", v, "category_id = ?", new Object[]{categoryId});
    }

    public boolean deleteItem(long id) {
        return db.delete("items", "id = ?", new Object[]{id}) > 0;
    }

    public int countDone() {
        return count("SELECT COUNT(*) AS c FROM items WHERE done = 1");
    }

    public int countPending() {
        return count("SELECT COUNT(*) AS c FROM items WHERE done = 0");
    }

    private int count(String sql) {
        List<Map<String, Object>> rs = db.query(sql, null);
        return rs.isEmpty() ? 0 : Db.num(rs.get(0), "c");
    }

    private int nextItemPosition(long categoryId) {
        List<Map<String, Object>> rs = db.query(
                "SELECT COALESCE(MAX(pos),0) AS m FROM items WHERE category_id = ?",
                new Object[]{categoryId});
        return rs.isEmpty() ? 0 : Db.num(rs.get(0), "m") + 1;
    }

    // ------------------------------------------------------------ скриншоты карт

    /** Сохраняет снимок: имя файла в приватном хранилище и дата. */
    public long addCardShot(String file) {
        if (file == null || file.trim().isEmpty()) {
            return -1L;
        }
        Map<String, Object> v = new LinkedHashMap<String, Object>();
        v.put("file", file.trim());
        v.put("created_at", System.currentTimeMillis());
        return db.insert("card_shots", v);
    }

    /** Снимки карт: новые сверху. */
    public List<CardShot> cardShots() {
        List<Map<String, Object>> rs = db.query(
                "SELECT id,file,created_at FROM card_shots ORDER BY created_at DESC, id DESC", null);
        List<CardShot> out = new ArrayList<CardShot>();
        for (Map<String, Object> r : rs) {
            CardShot s = new CardShot();
            s.id = Db.lng(r, "id");
            s.file = Db.str(r, "file");
            s.createdAt = Db.lng(r, "created_at");
            out.add(s);
        }
        return out;
    }

    /** Удаляет снимок из базы (файл удаляет вызывающий). */
    public boolean deleteCardShot(long id) {
        return db.delete("card_shots", "id = ?", new Object[]{id}) > 0;
    }

    // ------------------------------------------------------------------ настройки
    //
    // Состояния «свёрнут/развёрнут» больше нет: блок выполненного всегда раскрыт,
    // сохранять и восстанавливать нечего. Таблица settings остаётся в базе
    // ради совместимости (см. Schema.DDL).

    // -------------------------------------------------------------------- отправка

    /** Первый запуск: категории со скриншота и пара продуктов. */
    public void seedDefaults() {
        if (!categories().isEmpty()) {
            return;
        }
        Map<String, Long> ids = new LinkedHashMap<String, Long>();
        for (String name : Schema.DEFAULT_CATEGORIES) {
            ids.put(name, addCategory(name));
        }
        Long kitchen = ids.get("Кухня");
        Long pharmacy = ids.get("Аптека");
        if (kitchen != null) {
            addItem("Опаласкиватель средство", kitchen);
        }
        if (pharmacy != null) {
            addItem("Пенталгин", pharmacy);
        }
    }

    public boolean isEmpty() {
        return categories().isEmpty();
    }

    /** Сортировка продуктов внутри категории: номер, затем время добавления. */
    static final Comparator<Item> ORDER = new Comparator<Item>() {
        @Override
        public int compare(Item a, Item b) {
            if (a.pos != b.pos) {
                return Integer.compare(a.pos, b.pos);
            }
            if (a.position != b.position) {
                return Integer.compare(a.position, b.position);
            }
            if (a.createdAt != b.createdAt) {
                return Long.compare(a.createdAt, b.createdAt);
            }
            return Long.compare(a.id, b.id);
        }
    };

    static void sort(List<Item> list) {
        Collections.sort(list, ORDER);
    }
}
