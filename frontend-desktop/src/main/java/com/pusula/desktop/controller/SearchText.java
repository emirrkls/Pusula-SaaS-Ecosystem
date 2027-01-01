package com.pusula.desktop.controller;

import java.util.Locale;
import java.util.regex.Pattern;

final class SearchText {
    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private SearchText() {}

    static String normalize(String value) {
        if (value == null) return "";
        String lower = value.strip().toLowerCase(TURKISH)
                .replace('ı', 'i').replace('ş', 's').replace('ğ', 'g')
                .replace('ü', 'u').replace('ö', 'o').replace('ç', 'c');
        return SPACES.matcher(lower).replaceAll(" ");
    }
}
