// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import com.example.annapurna.databinding.ActivityAboutBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * About activity showing app info, developer profile, license, and family cookbook mission.
 */
public class AboutActivity extends BaseActivity {

    private static final String GITHUB_PROFILE = "https://github.com/ShashankS1011";
    static final String GITHUB_REPO = "https://github.com/ShashankS1011/Annapurna";
    private ActivityAboutBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAboutBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnAboutBack.setOnClickListener(v -> finish());
        binding.txtAboutVersion.setText(getString(R.string.version_label, BuildConfig.VERSION_NAME));

        binding.btnCheckUpdatesAbout.setOnClickListener(v -> performUpdateCheck());
        binding.cardDeveloperProfile.setOnClickListener(v -> openUrl(GITHUB_PROFILE));
        binding.txtCreatorCredit.setOnClickListener(v -> openUrl(GITHUB_PROFILE));
        binding.cardOpenSourceLicense.setOnClickListener(v -> showMitLicenseDialog());
        binding.btnViewLicense.setOnClickListener(v -> showMitLicenseDialog());
        binding.btnViewSourceRepo.setOnClickListener(v -> openUrl(GITHUB_REPO));
    }

    private void performUpdateCheck() {
        Toast.makeText(this, R.string.action_check_for_updates, Toast.LENGTH_SHORT).show();
        UpdateChecker.checkForUpdates(this, ((AnnapurnaApp) getApplication()).getDiskIOExecutor(),
                (hasUpdate, latestVersion, downloadUrl) -> runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (hasUpdate) {
                        String msg = getString(R.string.update_available_format, latestVersion);
                        binding.txtUpdateStatusAbout.setVisibility(android.view.View.VISIBLE);
                        binding.txtUpdateStatusAbout.setText(msg);
                        new MaterialAlertDialogBuilder(this)
                                .setTitle(R.string.action_check_for_updates)
                                .setMessage(msg)
                                .setPositiveButton(R.string.action_open_link, (dialog, which) -> openUrl(downloadUrl))
                                .setNegativeButton(R.string.action_cancel, null)
                                .show();
                    } else {
                        binding.txtUpdateStatusAbout.setVisibility(android.view.View.GONE);
                        Toast.makeText(this, getString(R.string.toast_latest_version, BuildConfig.VERSION_NAME), Toast.LENGTH_SHORT).show();
                    }
                }));
    }

    private void showMitLicenseDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_mit_license_title)
                .setMessage(R.string.dialog_mit_license_body)
                .setNeutralButton(R.string.about_action_source_code, (dialog, which) -> openUrl(GITHUB_REPO))
                .setPositiveButton(R.string.action_close, null)
                .show();
    }

    private void openUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            showOpenLinkFailedToast();
        }
    }

    void showOpenLinkFailedToast() {
        Toast.makeText(this, R.string.toast_open_link_failed, Toast.LENGTH_SHORT).show();
    }
}
