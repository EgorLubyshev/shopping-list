package com.lubyshev.shoppinglist;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Собирает плоский список строк экрана: категории с их продуктами,
 * внизу — блок «N выполнено» со всем, что уже куплено.
 *
 * Блок выполненного всегда раскрыт: сворачивать его нельзя, состояние
 * «свёрнуто/развёрнуто» не хранится и не восстанавливается.
 */
public class RowBuilder {

    private RowBuilder() {
    }

    public static List<Row> build(List<Category> cats, List<Item> items) {
        List<Row> rows = new ArrayList<Row>();

        Map<Long, List<Item>> byCat = new HashMap<Long, List<Item>>();
        for (Category c : cats) {
            byCat.put(c.id, new ArrayList<Item>());
        }
        for (Item it : items) {
            List<Item> bucket = byCat.get(it.categoryId);
            if (bucket == null) {
                bucket = new ArrayList<Item>();
                byCat.put(it.categoryId, bucket);
            }
            bucket.add(it);
        }

        int doneTotal = 0;
        for (Category c : cats) {
            List<Item> all = byCat.get(c.id);
            List<Item> pending = new ArrayList<Item>();
            List<Item> done = new ArrayList<Item>();
            for (Item it : all) {
                if (it.done) {
                    done.add(it);
                } else {
                    pending.add(it);
                }
            }
            doneTotal += done.size();
            Repo.sort(pending);

            Row catRow = new Row();
            catRow.type = Row.CATEGORY;
            catRow.id = c.id;
            catRow.categoryId = c.id;
            catRow.title = c.name;
            catRow.checked = !all.isEmpty() && pending.isEmpty();
            // Подписи «N поз.» под названием категории больше нет: счётчик
            // видно по продуктам внутри категории.
            rows.add(catRow);

            for (Item it : pending) {
                rows.add(itemRow(it, Row.ITEM));
            }
        }

        if (doneTotal > 0) {
            Row divider = new Row();
            divider.type = Row.DIVIDER;
            rows.add(divider);

            Row header = new Row();
            header.type = Row.DONE_HEADER;
            header.title = doneTotal + " выполнено";
            rows.add(header);

            // Блок выполненного всегда раскрыт: пункты идут сразу за заголовком.
            for (Category c : cats) {
                List<Item> done = new ArrayList<Item>();
                for (Item it : byCat.get(c.id)) {
                    if (it.done) {
                        done.add(it);
                    }
                }
                if (done.isEmpty()) {
                    continue;
                }
                Repo.sort(done);
                Row doneCat = new Row();
                doneCat.type = Row.DONE_CATEGORY;
                doneCat.id = c.id;
                doneCat.categoryId = c.id;
                doneCat.title = c.name;
                rows.add(doneCat);
                for (Item it : done) {
                    rows.add(itemRow(it, Row.DONE_ITEM));
                }
            }
        }
        return rows;
    }

    private static Row itemRow(Item it, int type) {
        Row r = new Row();
        r.type = type;
        r.id = it.id;
        r.categoryId = it.categoryId;
        r.title = it.name;
        return r;
    }
}
