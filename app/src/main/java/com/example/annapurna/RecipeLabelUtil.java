// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pure helpers for user-defined recipe labels. */
public final class RecipeLabelUtil {
    private RecipeLabelUtil() {}

    public static String normalizeName(String raw) {
        if (raw == null) return "";
        return raw.trim().replaceAll("\\s+", " ");
    }

    /** Parses comma-separated label input, dropping blanks and case-insensitive duplicates. */
    public static List<String> parseLabelInput(String raw) {
        Map<String, String> byKey = new LinkedHashMap<>();
        if (raw != null) {
            for (String part : raw.split(",")) {
                String name = normalizeName(part);
                if (!name.isEmpty()) byKey.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
            }
        }
        return new ArrayList<>(byKey.values());
    }

    public static List<String> normalizeNames(List<String> raw) {
        Map<String, String> byKey = new LinkedHashMap<>();
        if (raw != null) {
            for (String item : raw) {
                String name = normalizeName(item);
                if (!name.isEmpty()) byKey.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
            }
        }
        return new ArrayList<>(byKey.values());
    }

    public static String formatLabelInput(List<String> names) {
        return String.join(", ", normalizeNames(names));
    }

    /** selectedLabelId &lt;= 0 means no label filter. */
    public static boolean recipeHasLabel(int recipeId, int selectedLabelId, List<RecipeLabelCrossRef> crossRefs) {
        if (selectedLabelId <= 0) return true;
        if (crossRefs == null) return false;
        for (RecipeLabelCrossRef ref : crossRefs) {
            if (ref != null && ref.getRecipeId() == recipeId && ref.getLabelId() == selectedLabelId) return true;
        }
        return false;
    }
}
