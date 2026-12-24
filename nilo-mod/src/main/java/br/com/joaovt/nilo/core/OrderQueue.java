package br.com.joaovt.nilo.core;

import java.util.ArrayList;
import java.util.List;

/** Pedidos futuros do companheiro. O trabalho em andamento fica fora da fila. */
public final class OrderQueue<T> {
    public static final int LIMIT = 8;

    public record Entry<T>(T value, boolean paused) {}

    private final List<Entry<T>> items = new ArrayList<>(LIMIT);

    public boolean add(T value) {
        return add(value, false);
    }

    public boolean add(T value, boolean paused) {
        if (value == null || items.size() >= LIMIT) {
            return false;
        }
        items.add(new Entry<>(value, paused));
        return true;
    }

    public boolean replace(int index, T value) {
        if (!validIndex(index) || value == null) {
            return false;
        }
        Entry<T> current = items.get(index);
        items.set(index, new Entry<>(value, current.paused()));
        return true;
    }

    public boolean move(int from, int to) {
        if (!validIndex(from) || !validIndex(to)) {
            return false;
        }
        if (from == to) {
            return true;
        }
        Entry<T> entry = items.remove(from);
        items.add(to, entry);
        return true;
    }

    public boolean toggle(int index) {
        if (!validIndex(index)) {
            return false;
        }
        Entry<T> current = items.get(index);
        items.set(index, new Entry<>(current.value(), !current.paused()));
        return true;
    }

    public boolean remove(int index) {
        if (!validIndex(index)) {
            return false;
        }
        items.remove(index);
        return true;
    }

    public T poll() {
        for (int i = 0; i < items.size(); i++) {
            Entry<T> entry = items.get(i);
            if (!entry.paused()) {
                items.remove(i);
                return entry.value();
            }
        }
        return null;
    }

    public int size() { return items.size(); }

    public Entry<T> get(int index) { return items.get(index); }

    public List<Entry<T>> entries() {
        return List.copyOf(items);
    }

    public void clear() {
        items.clear();
    }

    private boolean validIndex(int index) {
        return index >= 0 && index < items.size();
    }
}
