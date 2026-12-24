package br.com.joaovt.nilo.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Quantidade aceita tanto na tela de pedidos quanto no comando. */
public final class OrderQuantity {
    private static final Pattern DECIMAL = Pattern.compile("^\\s*([0-9]+)\\s*$");
    private static final Pattern STACKS = Pattern.compile(
            "(?i)^\\s*([0-9]+)(?:p(?:\\s*\\+\\s*([0-9]+))?|\\s+pack(s?))\\s*$");

    private OrderQuantity() {}

    public static int parse(String text) {
        if (text == null) {
            throw invalid();
        }

        Matcher decimal = DECIMAL.matcher(text);
        if (decimal.matches()) {
            int logs = parseBounded(decimal.group(1), WoodOrder.MAX_LOGS);
            if (logs < 1) {
                throw invalid();
            }
            return logs;
        }

        Matcher stacks = STACKS.matcher(text);
        if (!stacks.matches()) {
            throw invalid();
        }

        int count = parseBounded(stacks.group(1), WoodOrder.MAX_STACKS);
        if (count < 1) {
            throw invalid();
        }

        if (stacks.group(3) != null) {
            boolean plural = !stacks.group(3).isEmpty();
            if (plural != (count > 1)) {
                throw invalid();
            }
            return count * WoodOrder.STACK;
        }

        int rest = stacks.group(2) == null ? 0 : parseBounded(stacks.group(2), WoodOrder.STACK - 1);
        int total = count * WoodOrder.STACK + rest;
        if (total > WoodOrder.MAX_LOGS) {
            throw invalid();
        }
        return total;
    }

    private static int parseBounded(String digits, int max) {
        int value = 0;
        for (int i = 0; i < digits.length(); i++) {
            int digit = digits.charAt(i) - '0';
            if (value > (max - digit) / 10) {
                throw invalid();
            }
            value = value * 10 + digit;
        }
        return value;
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Quantidade inválida");
    }
}
