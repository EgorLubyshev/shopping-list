package com.lubyshev.shoppinglist;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.List;
import java.util.Map;

/**
 * Проверка модуля хранения на настоящем SQLite в обычной JVM.
 * Модель минималистичная: категории и продукты в них, без количества, цены,
 * вложенности и памяти продуктов.
 */
public class RepoTest {

    private static int checks = 0;
    private static int failed = 0;

    private static void ok(String name, boolean cond) {
        checks++;
        if (cond) {
            System.out.println("  ok    " + name);
        } else {
            failed++;
            System.out.println("  FAIL  " + name);
        }
    }

    private static void eq(String name, Object expected, Object actual) {
        boolean same = expected == null ? actual == null : expected.equals(actual);
        ok(name + " [ожидалось " + expected + ", получено " + actual + "]", same);
    }

    private static Object scalar(Connection conn, String sql) throws Exception {
        java.sql.Statement st = conn.createStatement();
        try {
            java.sql.ResultSet rs = st.executeQuery(sql);
            try {
                if (!rs.next()) {
                    return null;
                }
                return rs.getObject(1);
            } finally {
                rs.close();
            }
        } finally {
            st.close();
        }
    }

    private static boolean hasMethod(Class<?> c, String name) {
        try {
            c.getDeclaredMethod(name);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static boolean hasField(Class<?> c, String name) {
        try {
            c.getDeclaredField(name);
            return true;
        } catch (NoSuchFieldException e) {
            return false;
        }
    }

    /** Есть ли метод с ровно такой сигнатурой. */
    private static boolean hasSignature(Class<?> c, String name, Class<?>... params) {
        try {
            c.getDeclaredMethod(name, params);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    public static void main(String[] args) throws Exception {
        Class.forName("org.sqlite.JDBC");
        Connection conn = DriverManager.getConnection("jdbc:sqlite::memory:");
        JdbcDb db = new JdbcDb(conn);
        for (String ddl : Schema.DDL) {
            db.exec(ddl);
        }
        Repo repo = new Repo(db);

        System.out.println("== 1. Пустая база ==");
        eq("категорий нет", Integer.valueOf(0), Integer.valueOf(repo.categories().size()));
        eq("продуктов нет", Integer.valueOf(0), Integer.valueOf(repo.allItems().size()));
        eq("некупленных нет", Integer.valueOf(0), Integer.valueOf(repo.countPending()));
        eq("купленных нет", Integer.valueOf(0), Integer.valueOf(repo.countDone()));

        System.out.println("== 2. Категории ==");
        long bread = repo.addCategory("Хлеб");
        ok("id категории получен", bread > 0);
        eq("повторное добавление вернуло тот же id", Long.valueOf(bread), Long.valueOf(repo.addCategory("Хлеб")));
        eq("поиск по имени без учёта регистра", Long.valueOf(bread), Long.valueOf(repo.categoryIdByName("хлеб")));
        long meat = repo.addCategory("Мясо");
        ok("вторая категория получила другой id", meat != bread);
        eq("категорий две", Integer.valueOf(2), Integer.valueOf(repo.categories().size()));
        eq("имя категории", "Хлеб", repo.category(bread).name);

        System.out.println("== 3. Продукты ==");
        long milk = repo.addItem("Молоко", bread);
        ok("id продукта получен", milk > 0);
        Item m = repo.item(milk);
        eq("название", "Молоко", m.name);
        eq("категория", Long.valueOf(bread), Long.valueOf(m.categoryId));
        eq("не куплен", Boolean.FALSE, Boolean.valueOf(m.done));
        eq("позиция первая", Integer.valueOf(1), Integer.valueOf(m.position));
        eq("продуктов в базе", Integer.valueOf(1), Integer.valueOf(repo.allItems().size()));
        long bread2 = repo.addItem("Хлеб ржаной", bread);
        eq("второй продукт встал следом", Integer.valueOf(2), Integer.valueOf(repo.item(bread2).position));

        System.out.println("== 4. Порядок в категории ==");
        List<Item> inBread = repo.itemsOfCategory(bread);
        eq("в категории два продукта", Integer.valueOf(2), Integer.valueOf(inBread.size()));
        eq("первый — Молоко", "Молоко", inBread.get(0).name);
        eq("второй — Хлеб ржаной", "Хлеб ржаной", inBread.get(1).name);

        System.out.println("== 5. Экран: строки списка ==");
        List<Row> rows = RowBuilder.build(repo.categories(), repo.allItems());
        eq("строк: 2 категории + 2 продукта", Integer.valueOf(4), Integer.valueOf(rows.size()));
        eq("первая строка — категория", Integer.valueOf(Row.CATEGORY), Integer.valueOf(rows.get(0).type));
        eq("вторая строка — продукт", Integer.valueOf(Row.ITEM), Integer.valueOf(rows.get(1).type));
        eq("в строке продукта — верный id", Long.valueOf(milk), Long.valueOf(rows.get(1).id));
        eq("у категории счётчик", "2 поз.", rows.get(0).meta);
        eq("у продукта нет метаданных", "", rows.get(1).meta);

        System.out.println("== 6. Отметка «куплено» ==");
        ok("отметка прошла", repo.setDone(milk, true));
        eq("купленных один", Integer.valueOf(1), Integer.valueOf(repo.countDone()));
        eq("некупленных осталось один", Integer.valueOf(1), Integer.valueOf(repo.countPending()));
        ok("снятие отметки прошло", repo.setDone(milk, false));
        eq("купленных не осталось", Integer.valueOf(0), Integer.valueOf(repo.countDone()));

        System.out.println("== 7. Блок «N выполнено» всегда раскрыт ==");
        repo.setDone(milk, true);
        rows = RowBuilder.build(repo.categories(), repo.allItems());
        eq("строк: 2 категории + 1 продукт + разделитель + заголовок + 2 строки блока",
                Integer.valueOf(7), Integer.valueOf(rows.size()));
        eq("разделитель перед блоком", Integer.valueOf(Row.DIVIDER), Integer.valueOf(rows.get(3).type));
        eq("заголовок блока", Integer.valueOf(Row.DONE_HEADER), Integer.valueOf(rows.get(4).type));
        eq("в заголовке число выполненных", "1 выполнено", rows.get(4).title);
        eq("категория выполненных", Integer.valueOf(Row.DONE_CATEGORY), Integer.valueOf(rows.get(5).type));
        eq("выполненный продукт", Integer.valueOf(Row.DONE_ITEM), Integer.valueOf(rows.get(6).type));
        eq("у выполненного продукта верный id", Long.valueOf(milk), Long.valueOf(rows.get(6).id));
        // блок выполненного показывается сразу — переключателя свёртывания нет
        rows = RowBuilder.build(repo.categories(), repo.allItems());
        eq("повторная сборка: блок по-прежнему раскрыт", Integer.valueOf(7), Integer.valueOf(rows.size()));
        eq("выполненный пункт на месте", Long.valueOf(milk), Long.valueOf(rows.get(6).id));
        ok("в модели строки нет признака «развёрнуто»", !hasField(Row.class, "expanded"));
        ok("сборка экрана не принимает признак свёрнутости",
                !hasSignature(RowBuilder.class, "build", List.class, List.class, boolean.class));
        ok("сборка экрана без признака свёрнутости есть",
                hasSignature(RowBuilder.class, "build", List.class, List.class));

        System.out.println("== 8. Категория отмечается целиком ==");
        int touched = repo.setCategoryDone(bread, true);
        eq("отмечены оба продукта категории", Integer.valueOf(2), Integer.valueOf(touched));
        eq("купленных два", Integer.valueOf(2), Integer.valueOf(repo.countDone()));
        repo.setCategoryDone(bread, false);
        eq("отметка снята со всей категории", Integer.valueOf(0), Integer.valueOf(repo.countDone()));

        System.out.println("== 9. Переименование и удаление категории ==");
        ok("переименование прошло", repo.renameCategory(meat, "Мясо и птица"));
        eq("имя обновилось", "Мясо и птица", repo.category(meat).name);
        ok("дубль имени отклонён", !repo.renameCategory(meat, "Хлеб"));
        repo.addItem("Курица", meat);
        eq("в категории один продукт", Integer.valueOf(1), Integer.valueOf(repo.itemsOfCategory(meat).size()));
        ok("удаление категории прошло", repo.deleteCategory(meat));
        eq("категория удалена", null, repo.category(meat));
        eq("её продукты удалены", Integer.valueOf(0), Integer.valueOf(repo.itemsOfCategory(meat).size()));

        System.out.println("== 10. Удаление по одному ==");
        ok("удаление продукта прошло", repo.deleteItem(bread2));
        eq("продукт остался один", Integer.valueOf(1), Integer.valueOf(repo.allItems().size()));
        ok("удаление выполненного продукта прошло", repo.deleteItem(milk));
        eq("продуктов не осталось", Integer.valueOf(0), Integer.valueOf(repo.allItems().size()));
        eq("купленных не осталось", Integer.valueOf(0), Integer.valueOf(repo.countDone()));
        ok("массовых операций в хранилище больше нет",
                !hasMethod(Repo.class, "clearDone") && !hasMethod(Repo.class, "clearItems"));

        System.out.println("== 11. Состояние свёртывания не хранится ==");
        ok("в хранилище больше нет настроек",
                !hasMethod(Repo.class, "setting") && !hasMethod(Repo.class, "setSetting"));
        eq("таблица настроек пуста", Long.valueOf(0L),
                Long.valueOf(((Number) scalar(conn, "SELECT COUNT(*) FROM settings")).longValue()));
        // старое сохранённое состояние «свёрнут» удаляется при обновлении базы
        db.exec("INSERT INTO settings (key,value) VALUES ('done_expanded','0')");
        eq("до миграции настройка лежит на месте", Long.valueOf(1L),
                Long.valueOf(((Number) scalar(conn,
                        "SELECT COUNT(*) FROM settings WHERE key='done_expanded'")).longValue()));
        for (String sql : Schema.MIGRATIONS) {
            db.exec(sql);
        }
        eq("после миграции настройки свёртывания нет", Long.valueOf(0L),
                Long.valueOf(((Number) scalar(conn,
                        "SELECT COUNT(*) FROM settings WHERE key='done_expanded'")).longValue()));

        System.out.println("== 12. Категории по умолчанию ==");
        Connection conn2 = DriverManager.getConnection("jdbc:sqlite::memory:");
        JdbcDb db2 = new JdbcDb(conn2);
        for (String ddl : Schema.DDL) {
            db2.exec(ddl);
        }
        Repo fresh = new Repo(db2);
        fresh.seedDefaults();
        eq("двенадцать категорий", Integer.valueOf(12), Integer.valueOf(fresh.categories().size()));
        eq("первая категория", "Хлеб", fresh.categories().get(0).name);
        eq("в «Кухне» один продукт", Integer.valueOf(1),
                Integer.valueOf(fresh.itemsOfCategory(fresh.categoryIdByName("Кухня")).size()));
        eq("в «Аптеке» один продукт", Integer.valueOf(1),
                Integer.valueOf(fresh.itemsOfCategory(fresh.categoryIdByName("Аптека")).size()));
        fresh.seedDefaults();
        eq("повторный запуск не дублирует", Integer.valueOf(12), Integer.valueOf(fresh.categories().size()));

        System.out.println("== 13. Перенос продукта в другую категорию ==");
        long catX = fresh.addCategory("X");
        long catY = fresh.addCategory("Y");
        long keep = fresh.addItem("Остаётся", catY);
        long moving = fresh.addItem("Переносимый", catX);
        ok("перенос выполнен", fresh.moveItemToCategory(moving, catY));
        eq("категория изменена", Long.valueOf(catY), Long.valueOf(fresh.item(moving).categoryId));
        eq("в новой категории два продукта", Integer.valueOf(2), Integer.valueOf(fresh.itemsOfCategory(catY).size()));
        ok("перенесённый встал в конец", fresh.itemsOfCategory(catY).get(1).id == moving);
        eq("прежний продукт не тронут", Long.valueOf(catY), Long.valueOf(fresh.item(keep).categoryId));
        ok("перенос в ту же категорию игнорируется", !fresh.moveItemToCategory(moving, catY));

        System.out.println("== 14. Перестановка категорий ==");
        java.util.List<Long> order = new java.util.ArrayList<Long>();
        for (Category c : fresh.categories()) {
            order.add(Long.valueOf(c.id));
        }
        java.util.Collections.reverse(order);
        fresh.reorderCategories(order);
        List<Category> after = fresh.categories();
        eq("порядок изменился", order.get(0), Long.valueOf(after.get(0).id));
        eq("позиция первой категории — 0", Integer.valueOf(0), Integer.valueOf(after.get(0).position));
        // «перезапуск» — новый экземпляр репозитория на той же базе
        Repo restarted = new Repo(db2);
        List<Category> afterRestart = restarted.categories();
        eq("порядок сохранился после перезапуска", order.get(0), Long.valueOf(afterRestart.get(0).id));
        eq("число категорий не изменилось", Integer.valueOf(order.size()), Integer.valueOf(afterRestart.size()));

        System.out.println("== 15. Убранные поля остаются пустыми ==");
        Connection conn3 = DriverManager.getConnection("jdbc:sqlite::memory:");
        JdbcDb db3 = new JdbcDb(conn3);
        for (String ddl : Schema.DDL) {
            db3.exec(ddl);
        }
        Repo mini = new Repo(db3);
        long c1 = mini.addCategory("Кофе");
        long i1 = mini.addItem("Эспрессо", c1);
        eq("вложенность не задаётся", null, scalar(conn3, "SELECT parent_id FROM items WHERE id = " + i1));
        eq("количество не задаётся", null, scalar(conn3, "SELECT qty FROM items WHERE id = " + i1));
        eq("цена не задаётся", null, scalar(conn3, "SELECT price FROM items WHERE id = " + i1));
        eq("память продуктов не пополняется", Long.valueOf(0L),
                Long.valueOf(((Number) scalar(conn3, "SELECT COUNT(*) FROM products")).longValue()));
        ok("в модели пункта нет количества, цены и родителя",
                !hasField(Item.class, "qty") && !hasField(Item.class, "price")
                        && !hasField(Item.class, "parentId"));

        System.out.println("== 16. Скриншоты карт ==");
        eq("снимков нет", Integer.valueOf(0), Integer.valueOf(repo.cardShots().size()));
        long shot1 = repo.addCardShot("1700000000000_card.png");
        ok("id снимка получен", shot1 > 0);
        long shot2 = repo.addCardShot("1700000000001_card.png");
        eq("снимков два", Integer.valueOf(2), Integer.valueOf(repo.cardShots().size()));
        eq("новый сверху", Long.valueOf(shot2), Long.valueOf(repo.cardShots().get(0).id));
        eq("имя файла", "1700000000001_card.png", repo.cardShots().get(0).file);
        ok("дата снимка задана", repo.cardShots().get(0).createdAt > 0L);
        eq("пустое имя не принимается", Long.valueOf(-1L), Long.valueOf(repo.addCardShot("  ")));
        ok("удаление снимка прошло", repo.deleteCardShot(shot1));
        eq("остался один снимок", Integer.valueOf(1), Integer.valueOf(repo.cardShots().size()));
        eq("удалённого снимка нет", Long.valueOf(0L),
                Long.valueOf(((Number) scalar(conn, "SELECT COUNT(*) FROM card_shots WHERE id = " + shot1)).longValue()));
        eq("в базе есть таблица снимков", Long.valueOf(1L),
                Long.valueOf(((Number) scalar(conn,
                        "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='card_shots'")).longValue()));
        // снимки переживают пересоздание репозитория (то же самое делает обновление apk)
        eq("после перезапуска снимок на месте", Long.valueOf(shot2),
                Long.valueOf(new Repo(db).cardShots().get(0).id));

        System.out.println("== 17. Вложенности нет ==");
        Row catRow = new Row();
        catRow.type = Row.CATEGORY;
        catRow.categoryId = 100L;
        Row otherItemRow = new Row();
        otherItemRow.type = Row.ITEM;
        otherItemRow.categoryId = 200L;
        Row sameItemRow = new Row();
        sameItemRow.type = Row.ITEM;
        sameItemRow.categoryId = 100L;
        Row doneItemRow = new Row();
        doneItemRow.type = Row.DONE_ITEM;
        doneItemRow.categoryId = 100L;
        Row doneHeaderRow = new Row();
        doneHeaderRow.type = Row.DONE_HEADER;
        Row doneCatRow = new Row();
        doneCatRow.type = Row.DONE_CATEGORY;
        doneCatRow.categoryId = 100L;

        eq("drop на категорию — переезд в неё", Long.valueOf(100L),
                Long.valueOf(DragRules.targetCategory(catRow, 999L)));
        eq("drop на продукт другой категории — переезд в её категорию", Long.valueOf(200L),
                Long.valueOf(DragRules.targetCategory(otherItemRow, 100L)));
        eq("drop на продукт своей категории — ничего", Long.valueOf(0L),
                Long.valueOf(DragRules.targetCategory(sameItemRow, 100L)));
        eq("drop в пустое место — ничего", Long.valueOf(0L),
                Long.valueOf(DragRules.targetCategory(null, 100L)));
        eq("drop на выполненный пункт — ничего", Long.valueOf(0L),
                Long.valueOf(DragRules.targetCategory(doneItemRow, 100L)));
        eq("drop на заголовок блока выполненного — ничего", Long.valueOf(0L),
                Long.valueOf(DragRules.targetCategory(doneHeaderRow, 100L)));
        eq("drop на выполненную категорию — ничего", Long.valueOf(0L),
                Long.valueOf(DragRules.targetCategory(doneCatRow, 100L)));
        ok("в модели пункта нет поля родителя", !hasField(Item.class, "parentId"));
        ok("в модели строки нет поля родителя",
                !hasField(Row.class, "parentId") && !hasField(Row.class, "parent"));
        ok("в правилах перетаскивания нет поля родителя", !hasField(DragRules.class, "parentId"));

        long flatCat = fresh.addCategory("Плоская");
        long flatItem = fresh.addItem("Плоский продукт", flatCat);
        long otherCat = fresh.addCategory("Другая");
        long otherItem = fresh.addItem("Чужой продукт", otherCat);
        eq("у нового пункта parent_id пуст", null,
                scalar(conn2, "SELECT parent_id FROM items WHERE id = " + flatItem));
        otherItemRow.categoryId = otherCat;
        eq("drop на продукт другой категории — переезд", Long.valueOf(otherCat),
                Long.valueOf(DragRules.targetCategory(otherItemRow, flatCat)));
        ok("переезд выполнен", fresh.moveItemToCategory(flatItem, otherCat));
        eq("категория изменилась", Long.valueOf(otherCat), Long.valueOf(fresh.item(flatItem).categoryId));
        eq("после переезда parent_id пуст", null,
                scalar(conn2, "SELECT parent_id FROM items WHERE id = " + flatItem));
        ok("переезд в ту же категорию игнорируется", !fresh.moveItemToCategory(flatItem, otherCat));
        eq("категория не изменилась", Long.valueOf(otherCat), Long.valueOf(fresh.item(flatItem).categoryId));
        eq("вложенный пункт не появился — оба пункта в категории", Long.valueOf(2L),
                Long.valueOf(fresh.itemsOfCategory(otherCat).size()));
        eq("другие пункты на месте", "Чужой продукт", fresh.item(otherItem).name);

        System.out.println("== 18. Миграция базы: вложенность обнуляется ==");
        Connection conn4 = DriverManager.getConnection("jdbc:sqlite::memory:");
        JdbcDb db4 = new JdbcDb(conn4);
        for (String ddl : Schema.DDL) {
            db4.exec(ddl);
        }
        db4.exec("INSERT INTO items (id,name,category_id,parent_id,done,position,created_at)"
                + " VALUES (10,'Вложенный',1,7,0,1,1)");
        db4.exec("INSERT INTO items (id,name,category_id,parent_id,done,position,created_at)"
                + " VALUES (11,'Обычный',1,NULL,0,2,2)");
        eq("до миграции parent_id заполнен", Long.valueOf(7L),
                Long.valueOf(((Number) scalar(conn4, "SELECT parent_id FROM items WHERE id = 10")).longValue()));
        for (String sql : Schema.MIGRATIONS) {
            db4.exec(sql);
        }
        eq("после миграции parent_id пуст", null, scalar(conn4, "SELECT parent_id FROM items WHERE id = 10"));
        eq("у обычного пункта тоже пусто", null, scalar(conn4, "SELECT parent_id FROM items WHERE id = 11"));
        eq("пункты остались в базе", Long.valueOf(2L),
                Long.valueOf(((Number) scalar(conn4, "SELECT COUNT(*) FROM items")).longValue()));
        Repo afterMigration = new Repo(db4);
        eq("старый вложенный пункт виден как обычный", Long.valueOf(2L),
                Long.valueOf(afterMigration.itemsOfCategory(1L).size()));
        eq("название сохранилось", "Вложенный", afterMigration.item(10L).name);
        eq("прежняя категория сохранена", Long.valueOf(1L), Long.valueOf(afterMigration.item(10L).categoryId));

        System.out.println("== 19. Блок выполненного: снятие отметки возвращает пункт в основной список ==");
        Connection conn5 = DriverManager.getConnection("jdbc:sqlite::memory:");
        JdbcDb db5 = new JdbcDb(conn5);
        for (String ddl : Schema.DDL) {
            db5.exec(ddl);
        }
        Repo block = new Repo(db5);
        long catA = block.addCategory("Овощи");
        long catB = block.addCategory("Фрукты");
        long bought = block.addItem("Яблоки", catA);
        block.addItem("Груши", catB);
        block.setDone(bought, true);
        List<Row> blockRows = RowBuilder.build(block.categories(), block.allItems());
        // 2 категории + 1 некупленный продукт + разделитель + заголовок + 2 строки блока
        eq("блок выполненного раскрыт сразу, без переключения", Integer.valueOf(7),
                Integer.valueOf(blockRows.size()));
        eq("последняя строка — выполненный пункт", Integer.valueOf(Row.DONE_ITEM),
                Integer.valueOf(blockRows.get(blockRows.size() - 1).type));
        eq("выполненный пункт отмечен (done=1)", Boolean.TRUE,
                Boolean.valueOf(block.item(bought).done));

        // снятие отметки «куплено» — пункт возвращается в основной список
        ok("снятие отметки прошло", block.setDone(bought, false));
        List<Row> backRows = RowBuilder.build(block.categories(), block.allItems());
        eq("блок выполненного исчез", Integer.valueOf(4), Integer.valueOf(backRows.size()));
        eq("пункт снова в основном списке", Integer.valueOf(Row.ITEM),
                Integer.valueOf(backRows.get(1).type));
        eq("тот же самый пункт", Long.valueOf(bought), Long.valueOf(backRows.get(1).id));
        eq("пункт снова невыкупленный", Boolean.FALSE, Boolean.valueOf(block.item(bought).done));
        eq("в блоке выполненного пусто", Integer.valueOf(0), Integer.valueOf(block.countDone()));

        // отметка снова — пункт вернулся в блок выполненного
        block.setDone(bought, true);
        eq("пункт снова выполнен", Boolean.TRUE, Boolean.valueOf(block.item(bought).done));
        List<Row> againRows = RowBuilder.build(block.categories(), block.allItems());
        eq("блок выполненного снова раскрыт", Integer.valueOf(7), Integer.valueOf(againRows.size()));
        eq("пункт снова в блоке выполненного", Integer.valueOf(Row.DONE_ITEM),
                Integer.valueOf(againRows.get(againRows.size() - 1).type));

        System.out.println();
        if (failed == 0) {
            System.out.println("ВСЕ ПРОВЕРКИ ПРОЙДЕНЫ (" + checks + ")");
        } else {
            System.out.println("ПРОВАЛЕНО проверок: " + failed + " из " + checks);
            System.exit(1);
        }
    }
}
