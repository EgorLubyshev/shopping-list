package com.lubyshev.shoppinglist;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Filter;
import android.widget.Filterable;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Подсказки по ранее введённым продуктам (совпадение по подстроке). */
public class SuggestAdapter extends BaseAdapter implements Filterable {

    private final Context ctx;
    private final List<Product> all;
    private final List<Product> shown = new ArrayList<Product>();
    private final Filter filter;

    public SuggestAdapter(Context ctx, List<Product> products) {
        this.ctx = ctx;
        this.all = new ArrayList<Product>(products);
        this.filter = new Filter() {
            @Override
            protected FilterResults performFiltering(CharSequence constraint) {
                String q = constraint == null ? "" : constraint.toString().trim().toLowerCase();
                List<Product> res = new ArrayList<Product>();
                for (Product p : all) {
                    if (q.isEmpty() || p.name.toLowerCase().contains(q)) {
                        res.add(p);
                    }
                }
                Collections.sort(res, new Comparator<Product>() {
                    @Override
                    public int compare(Product a, Product b) {
                        return Long.compare(b.lastUsed, a.lastUsed);
                    }
                });
                if (res.size() > 8) {
                    res = new ArrayList<Product>(res.subList(0, 8));
                }
                FilterResults fr = new FilterResults();
                fr.values = res;
                fr.count = res.size();
                return fr;
            }

            @Override
            protected void publishResults(CharSequence constraint, FilterResults results) {
                shown.clear();
                if (results != null && results.values != null) {
                    for (Object o : (List<?>) results.values) {
                        shown.add((Product) o);
                    }
                }
                notifyDataSetChanged();
            }
        };
    }

    public Product shownAt(int position) {
        return position >= 0 && position < shown.size() ? shown.get(position) : null;
    }

    @Override
    public int getCount() {
        return shown.size();
    }

    @Override
    public Object getItem(int position) {
        return shownAt(position);
    }

    @Override
    public long getItemId(int position) {
        Product p = shownAt(position);
        return p == null ? position : p.id;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        TextView tv = (TextView) convertView;
        if (tv == null) {
            tv = (TextView) LayoutInflater.from(ctx).inflate(android.R.layout.simple_dropdown_item_1line, parent, false);
        }
        Product p = shownAt(position);
        tv.setText(p == null ? "" : p.name);
        return tv;
    }

    @Override
    public Filter getFilter() {
        return filter;
    }
}
