// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.concurrent.TimeUnit;

/**
 * On-device translator backed by ML Kit Language Identification + Translate.
 *
 * <p>Why on-device rather than a translation API (issue #116): the imported text
 * never leaves the phone, there is no per-request cost or API key, and once a
 * language pack is downloaded translation also works offline. The trade-off is a
 * one-time language-pack download (roughly 30 MB per language), so downloads are
 * restricted to Wi-Fi; until a pack is present, translation simply fails and the
 * import keeps the original text. A timed-out download keeps running in the
 * background, so a later import can succeed without any user action.
 *
 * <p>All calls block with a timeout and must run off the main thread; the caller
 * closes this instance when the import finishes.
 */
public final class MlKitMetadataTranslator implements ImportTranslationUtil.Translator, AutoCloseable {

    private static final long IDENTIFY_TIMEOUT_SECONDS = 5;
    private static final long MODEL_DOWNLOAD_TIMEOUT_SECONDS = 30;
    private static final long TRANSLATE_TIMEOUT_SECONDS = 5;

    private LanguageIdentifier languageIdentifier;
    private Translator translator;
    private String translatorPair;

    @Override
    public String identifyLanguage(String sample) throws Exception {
        if (languageIdentifier == null) {
            languageIdentifier = LanguageIdentification.getClient();
        }
        return Tasks.await(
                languageIdentifier.identifyLanguage(sample),
                IDENTIFY_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    @Override
    public String translate(String text, String sourceLanguage, String targetLanguage) throws Exception {
        Translator active = translatorFor(sourceLanguage, targetLanguage);
        return Tasks.await(active.translate(text), TRANSLATE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    private Translator translatorFor(String sourceLanguage, String targetLanguage) throws Exception {
        String pair = sourceLanguage + "->" + targetLanguage;
        if (translator != null && pair.equals(translatorPair)) {
            return translator;
        }
        String mlKitLanguage = TranslateLanguage.fromLanguageTag(sourceLanguage);
        String mlKitTarget = TranslateLanguage.fromLanguageTag(targetLanguage);
        if (mlKitLanguage == null || mlKitTarget == null) {
            throw new IllegalArgumentException(
                    "Unsupported language pair: " + sourceLanguage + "->" + targetLanguage);
        }
        if (translator != null) translator.close();
        TranslatorOptions options = new TranslatorOptions.Builder()
                .setSourceLanguage(mlKitLanguage)
                .setTargetLanguage(mlKitTarget)
                .build();
        translator = Translation.getClient(options);
        translatorPair = pair;
        // Throws (and the import falls back to the original) when offline, not on
        // Wi-Fi, or the pack is still downloading after the timeout.
        Tasks.await(
                translator.downloadModelIfNeeded(
                        new DownloadConditions.Builder().requireWifi().build()),
                MODEL_DOWNLOAD_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        return translator;
    }

    @Override
    public void close() {
        if (languageIdentifier != null) {
            languageIdentifier.close();
            languageIdentifier = null;
        }
        if (translator != null) {
            translator.close();
            translator = null;
            translatorPair = null;
        }
    }
}
