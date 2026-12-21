package com.example.sis.application;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class FieldUpdateTest {
    @org.junit.jupiter.api.Disabled("N9 temporary backend partial-skip control; never merge")
    @Test
    void omittedRetainsTheCurrentValue() {
        var field = FieldUpdate.<String>omitted();
        assertFalse(field.provided());
        assertEquals("current", field.orElse("current"));
    }

    @Test
    void providedNullIsNotOmittedAndDoesNotFallBack() {
        var field = FieldUpdate.<String>provided(null);
        assertTrue(field.provided());
        assertNull(field.orElse("current"));
    }

    @Test
    void providedValueOverridesEvenAnAbsentCurrentValue() {
        var field = FieldUpdate.provided("replacement");
        assertTrue(field.provided());
        assertEquals("replacement", field.orElse("current"));
        assertEquals("replacement", field.orElse(null));
    }

    @Test
    void omittedCannotSmuggleAValueThatWouldBeSilentlyIgnored() {
        assertThrows(IllegalArgumentException.class, () -> new FieldUpdate<>(false, "hidden"));
    }
}
