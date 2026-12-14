package com.example.sis.application;

/**
 * Internal update presence, shared by #57/#58 commands. Not a JSON binding:
 * provided(null) is different from omitted(). No public HTTP policy is defined.
 */
public record FieldUpdate<T>(boolean provided, T value) {
    public FieldUpdate {
        if (!provided && value != null) {
            throw new IllegalArgumentException("An omitted field cannot carry a value");
        }
    }

    public static <T> FieldUpdate<T> omitted() {
        return new FieldUpdate<>(false, null);
    }

    public static <T> FieldUpdate<T> provided(T value) {
        return new FieldUpdate<>(true, value);
    }

    public T orElse(T current) {
        return provided ? value : current;
    }
}
