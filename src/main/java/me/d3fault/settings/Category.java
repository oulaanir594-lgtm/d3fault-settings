package me.d3fault.settings;

import java.util.List;

/** One button of the main menu and the page behind it. */
final class Category {
    final String key;
    final char symbol;
    final ItemDef item;
    final List<String> description;
    final String title;
    final List<String> layout;

    Category(String key, char symbol, ItemDef item, List<String> description, String title, List<String> layout) {
        this.key = key;
        this.symbol = symbol;
        this.item = item;
        this.description = description;
        this.title = title;
        this.layout = layout;
    }
}
