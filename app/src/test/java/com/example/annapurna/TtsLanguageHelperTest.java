// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TtsLanguageHelperTest {

    @Test
    public void hindiSelectionResolvesToHindiIndia() {
        assertEquals(new Locale("hi", "IN"),
                TtsLanguageHelper.resolveLocale("hi", Locale.US));
        assertEquals(new Locale("hi", "IN"),
                TtsLanguageHelper.resolveLocale("hi-IN", Locale.US));
        assertEquals(new Locale("mr", "IN"),
                TtsLanguageHelper.resolveLocale("mr", Locale.US));
        assertEquals(Locale.US,
                TtsLanguageHelper.resolveLocale("system", Locale.US));
        assertEquals("system", TtsLanguageHelper.normalizeLanguageCode(null));
        assertEquals("system", TtsLanguageHelper.normalizeLanguageCode("fr"));
    }

    @Test
    public void fallbackChainTriesHindiBeforeEnglish() {
        List<Locale> chain = TtsLanguageHelper.fallbackChain(new Locale("hi", "IN"));
        assertEquals("hi", chain.get(0).getLanguage());
        assertEquals("IN", chain.get(0).getCountry());
        assertEquals("hi", chain.get(1).getLanguage());
        assertEquals("en", chain.get(chain.size() - 1).getLanguage());
    }

    @Test
    public void voiceScorePrefersExactOfflineHindiVoice() {
        int exactOffline = TtsLanguageHelper.voiceScore(
                new Locale("hi", "IN"), new Locale("hi", "IN"), false, 300);
        int exactOnline = TtsLanguageHelper.voiceScore(
                new Locale("hi", "IN"), new Locale("hi", "IN"), true, 500);
        int genericHindi = TtsLanguageHelper.voiceScore(
                new Locale("hi"), new Locale("hi", "IN"), false, 300);
        int english = TtsLanguageHelper.voiceScore(
                Locale.ENGLISH, new Locale("hi", "IN"), false, 500);
        assertTrue(exactOffline > exactOnline);
        assertTrue(exactOnline > genericHindi);
        assertEquals(-1, english);
    }

    @Test
    public void hindiSpeechExpandsUnitsFractionsAndTemperature() {
        String spoken = TtsLanguageHelper.normalizeForSpeech(
                "Add ½ tsp salt, 2 tbsp oil, 200 g paneer and cook 5 minutes at 180°C",
                new Locale("hi", "IN"));
        assertTrue(spoken.contains("आधा छोटा चम्मच"));
        assertTrue(spoken.contains("2 बड़ा चम्मच"));
        assertTrue(spoken.contains("200 ग्राम"));
        assertTrue(spoken.contains("5 मिनट"));
        assertTrue(spoken.contains("180 डिग्री सेल्सियस"));
    }

    @Test
    public void hindiTextPassesThroughAndEnglishIsUntouched() {
        assertEquals("नमक डालें और 2 मिनट पकाएँ",
                TtsLanguageHelper.normalizeForSpeech(
                        "नमक डालें और 2 मिनट पकाएँ", new Locale("hi", "IN")));
        assertEquals("Add 1 tsp salt",
                TtsLanguageHelper.normalizeForSpeech("Add 1 tsp salt", Locale.ENGLISH));
        assertEquals("चरण 2 / 5. नमक डालें",
                TtsLanguageHelper.spokenStep("चरण 2 / 5", "नमक डालें",
                        new Locale("hi", "IN")));
    }
}
