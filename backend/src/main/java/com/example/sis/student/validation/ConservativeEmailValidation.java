package com.example.sis.student.validation;

/**
 * Basic unquoted mailbox checks only; not a complete approved RFC/EAI policy.
 * No ASCII-only or length restriction. Full format/IDN/address-literal policy
 * remains separate from Arda's approved canonicalization algorithm.
 */
final class ConservativeEmailValidation {
    private ConservativeEmailValidation() {
    }

    static void requireWellFormed(String value) {
        int at = value.indexOf('@');
        if (at <= 0 || at != value.lastIndexOf('@') || at == value.length() - 1
                || value.codePoints().anyMatch(c -> Character.isWhitespace(c)
                        || Character.isSpaceChar(c) || Character.isISOControl(c))) {
            throw new IllegalArgumentException("Email has an invalid basic mailbox shape");
        }
        String local = value.substring(0, at);
        String domain = value.substring(at + 1);
        if (local.startsWith(".") || local.endsWith(".") || local.contains("..")
                || domain.startsWith(".") || domain.endsWith(".") || domain.contains("..")) {
            throw new IllegalArgumentException("Email has an invalid dot placement");
        }
        for (String label : domain.split("\\.", -1)) {
            if (label.startsWith("-") || label.endsWith("-")) {
                throw new IllegalArgumentException("Email has an invalid domain label");
            }
        }
    }
}
