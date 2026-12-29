package com.lubyshev.shoppinglist;

public class Category {
    public long id;
    public String name = "";
    public int position;

    @Override
    public String toString() {
        return name;
    }
}
