package com.pusula.desktop.controller;

import com.pusula.desktop.dto.AccountPartyDTO;
import com.pusula.desktop.util.TableUiHelper;
import javafx.beans.Observable;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.util.function.BiPredicate;
import java.util.regex.Pattern;

/** Searches already-loaded rows without changing totals, export scope or table sorting. */
final class FinanceSearch {
    private static final Pattern PHONE_INPUT = Pattern.compile("[+()\\d.\\s-]+");
    private static final Pattern NON_DIGITS = Pattern.compile("\\D");
    private final String text;
    private final String digits;

    FinanceSearch(String query) {
        text = SearchText.normalize(query);
        digits = PHONE_INPUT.matcher(text).matches() ? phoneDigits(text) : "";
    }

    boolean matches(String value) {
        return text.isEmpty() || SearchText.normalize(value).contains(text);
    }

    boolean matchesPhone(String phone) {
        if (digits.isEmpty() || phone == null) return false;
        String number = phoneDigits(phone);
        if (number.length() == 10 && !number.startsWith("0")) number = "0" + number;
        return number.contains(digits);
    }

    boolean matchesCard(AccountPartyDTO card) {
        return matches(card.getDisplayName()) || matches(card.getLegalName())
                || matches(card.getContactPerson()) || matchesPhone(card.getPhone())
                || matches(card.getTaxNumber()) || matches(card.getEmail());
    }

    private static String phoneDigits(String value) {
        String digits = NON_DIGITS.matcher(value).replaceAll("");
        if (digits.startsWith("0090") && digits.length() > 4) return "0" + digits.substring(4);
        if (digits.startsWith("90") && (digits.length() == 12 || value.startsWith("+"))) {
            return "0" + digits.substring(2);
        }
        return digits;
    }

    static <T> void bind(TableView<T> table, ObservableList<T> rows, TextField field, Button clear,
                         BiPredicate<FinanceSearch, T> match, Observable... filters) {
        var filtered = new FilteredList<>(rows);
        var sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        TableUiHelper.fitColumnsWhenPossible(table);

        var empty = table.getPlaceholder();
        var noMatches = new Label("Aramanıza uygun kayıt bulunamadı.");
        noMatches.getStyleClass().add("empty-state");
        Runnable update = () -> {
            FinanceSearch query = new FinanceSearch(field.getText());
            filtered.setPredicate(row -> match.test(query, row));
            table.setPlaceholder(query.text.isEmpty() ? empty : noMatches);
        };
        field.textProperty().addListener((obs, before, after) -> update.run());
        for (Observable filter : filters) filter.addListener(obs -> update.run());
        clear.disableProperty().bind(field.textProperty().isEmpty());
        clear.setOnAction(event -> {
            field.clear();
            field.requestFocus();
        });
        update.run();
    }
}
