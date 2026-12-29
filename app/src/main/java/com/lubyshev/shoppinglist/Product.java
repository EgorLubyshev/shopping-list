package com.lubyshev.shoppinglist;

/** Память продуктов: то, что пользователь уже вводил. */
public class Product {
    public long id;
    public String name = "";
    public Long categoryId;
    public Double qty;
    public Double price;
    public long lastUsed;
}
