/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.util;

/**
 * Advisory strength rating for passwords the user types.
 * <p>
 * KeyCrate never blocks an operation because of this rating: the bulk password change accepts any
 * non-empty password and only <em>suggests</em> something stronger. Keeping the rating here (instead
 * of inside the dialog) makes it testable offline.
 * </p>
 */
public final class PasswordStrength {

    /** Coarse rating shown to the user as advice. */
    public enum Level {
        WEAK,
        MEDIUM,
        STRONG
    }

    private PasswordStrength() {
    }

    /** Rates a password; {@code null} and empty strings are {@link Level#WEAK}. */
    public static Level of(String password) {
        if (password == null || password.isEmpty()) {
            return Level.WEAK;
        }
        boolean lower = false;
        boolean upper = false;
        boolean digit = false;
        boolean symbol = false;
        for (int i = 0; i < password.length(); i++) {
            char c = password.charAt(i);
            if (c >= 'a' && c <= 'z') {
                lower = true;
            } else if (c >= 'A' && c <= 'Z') {
                upper = true;
            } else if (c >= '0' && c <= '9') {
                digit = true;
            } else {
                symbol = true;
            }
        }
        int classes = (lower ? 1 : 0) + (upper ? 1 : 0) + (digit ? 1 : 0) + (symbol ? 1 : 0);

        int lengthScore;
        int length = password.length();
        if (length < 8) {
            lengthScore = 0;
        } else if (length < 12) {
            lengthScore = 1;
        } else if (length < 16) {
            lengthScore = 2;
        } else {
            lengthScore = 3;
        }
        int classScore = Math.max(0, classes - 1);

        int total = lengthScore + classScore;
        if (total >= 5) {
            return Level.STRONG;
        }
        if (total >= 3) {
            return Level.MEDIUM;
        }
        return Level.WEAK;
    }
}
