// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.viewpager2.widget.ViewPager2;

import com.example.annapurna.databinding.ActivityOnboardingBinding;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.ArrayList;
import java.util.List;

/**
 * Onboarding screen showing new users an introduction to Annapurna's core features.
 */
public class OnboardingActivity extends BaseActivity {

    public static final String KEY_HAS_COMPLETED_ONBOARDING = "has_completed_onboarding";

    private ActivityOnboardingBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOnboardingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        List<OnboardingPagerAdapter.OnboardingPage> pages = new ArrayList<>();
        pages.add(new OnboardingPagerAdapter.OnboardingPage(
                R.drawable.ic_handi_logo,
                getString(R.string.onboarding_title_1),
                getString(R.string.onboarding_desc_1)
        ));
        pages.add(new OnboardingPagerAdapter.OnboardingPage(
                R.drawable.ic_videocam,
                getString(R.string.onboarding_title_2),
                getString(R.string.onboarding_desc_2)
        ));
        pages.add(new OnboardingPagerAdapter.OnboardingPage(
                R.drawable.ic_timer,
                getString(R.string.onboarding_title_3),
                getString(R.string.onboarding_desc_3)
        ));
        pages.add(new OnboardingPagerAdapter.OnboardingPage(
                R.drawable.ic_grocery_list,
                getString(R.string.onboarding_title_4),
                getString(R.string.onboarding_desc_4)
        ));

        OnboardingPagerAdapter adapter = new OnboardingPagerAdapter(pages);
        binding.viewPagerOnboarding.setAdapter(adapter);

        new TabLayoutMediator(binding.tabIndicator, binding.viewPagerOnboarding,
                (tab, position) -> {}).attach();

        binding.viewPagerOnboarding.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                boolean isLastPage = position == pages.size() - 1;
                binding.btnNext.setText(isLastPage
                        ? R.string.action_get_started
                        : R.string.action_next);
                binding.btnSkip.setVisibility(isLastPage ? View.INVISIBLE : View.VISIBLE);
            }
        });

        binding.btnSkip.setOnClickListener(v -> completeOnboarding());
        binding.btnNext.setOnClickListener(v -> {
            int current = binding.viewPagerOnboarding.getCurrentItem();
            if (current < pages.size() - 1) {
                binding.viewPagerOnboarding.setCurrentItem(current + 1, true);
            } else {
                completeOnboarding();
            }
        });
    }

    private void completeOnboarding() {
        ThemeHelper.getPrefs(this).edit()
                .putBoolean(KEY_HAS_COMPLETED_ONBOARDING, true)
                .apply();

        if (isTaskRoot()) {
            startActivity(new Intent(this, MainActivity.class));
        }
        finish();
    }
}
