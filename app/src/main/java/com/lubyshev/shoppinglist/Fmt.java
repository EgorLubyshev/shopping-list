package com.lubyshev.shoppinglist;

import java.text.NumberFormat;
import java.util.Locale;

public final class Fmt {

    private Fmt() {
    }

    public static String money(double v) {
        NumberFormat nf = NumberFormat.getNumberInstance(new Locale("ru", "RU"));
        nf.setMinimumFractionDigits(0);
        nf.setMaximumFractionDigits(2);
        return nf.format(v) + " ₽";
    }

    /** Число без лишних нулей: 2 -> "2", 2.5 -> "2,5". */
    public static String num(Double v) {
        if (v == null) {
            return "";
        }
        if (v == Math.floor(v) && !v.isInfinite()) {
            return String.valueOf((long) v.doubleValue());
        }
        NumberFormat nf = NumberFormat.getNumberInstance(new Locale("ru", "RU"));
        nf.setMinimumFractionDigits(0);
        nf.setMaximumFractionDigits(2);
        return nf.format(v);
    }
}
