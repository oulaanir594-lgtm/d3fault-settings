package me.d3fault.settings;

/** One switch from the toggles: section of config.yml. */
final class Toggle {
    enum Type { PERMISSION, COMMAND }

    final String id;
    final char symbol;
    final Type type;
    final String permission;
    final boolean inverted;
    final String command;
    final boolean console;
    final String statePlaceholder;

    Toggle(String id, char symbol, Type type, String permission, boolean inverted, String command,
           boolean console, String statePlaceholder) {
        this.id = id;
        this.symbol = symbol;
        this.type = type;
        this.permission = permission;
        this.inverted = inverted;
        this.command = command;
        this.console = console;
        this.statePlaceholder = statePlaceholder;
    }
}
