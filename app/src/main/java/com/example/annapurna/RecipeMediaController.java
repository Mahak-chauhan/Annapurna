// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.core.content.FileProvider;
import androidx.fragment.app.FragmentActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;

import com.bumptech.glide.Glide;
import com.example.annapurna.databinding.ActivityRecipeDetailBinding;

import java.io.File;

/**
 * Encapsulates ExoPlayer local video playback, YouTube/Instagram inline WebView embeds,
 * fullscreen WebChromeClient handling, and external video launching for RecipeDetailActivity.
 */
public class RecipeMediaController {

    public interface HostCallbacks {
        void onApplyKeepScreenOn();
        void onSavePlaybackPosition(long newPosition);
    }

    private static final String TAG = "RecipeMedia";

    private final FragmentActivity activity;
    private final ActivityRecipeDetailBinding binding;
    private final HostCallbacks callbacks;

    private ExoPlayer player;
    private long playbackPosition = 0L;
    private String loadedMediaKey = "";
    private boolean isInlineWebPlayerActive = false;
    private boolean isLocalVideoMode = false;
    private boolean isLocalVideoStarted = false;
    private String activeEmbedSource = "";
    private String activeVideoUrl = "";
    private String activeThumbUrl = "";

    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private FrameLayout fullscreenContainer;
    private WebChromeClient customWebChromeClient;

    public RecipeMediaController(
            FragmentActivity activity,
            ActivityRecipeDetailBinding binding,
            HostCallbacks callbacks
    ) {
        this.activity = activity;
        this.binding = binding;
        this.callbacks = callbacks;
    }

    // JavaScript is required exclusively for embedded YouTube/Instagram players restricted by LinkParserUtil.isAllowedEmbedUri.
    @SuppressLint("SetJavaScriptEnabled")
    public void setupWebView() {
        WebSettings settings = binding.webViewPlayer.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);

        binding.webViewPlayer.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request != null ? request.getUrl() : null;
                if (uri == null) return true;
                if (LinkParserUtil.isAllowedEmbedUri(uri.toString())) {
                    return false;
                }
                if (!request.isForMainFrame()) {
                    return true;
                }
                String scheme = uri.getScheme();
                if ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme)) {
                    try {
                        activity.startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception ignored) {
                    }
                }
                return true;
            }
        });

        customWebChromeClient = new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    onHideCustomView();
                    return;
                }

                customView = view;
                customViewCallback = callback;

                fullscreenContainer = new FrameLayout(activity);
                fullscreenContainer.setBackgroundColor(0xFF000000);
                fullscreenContainer.addView(customView, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                ));

                ViewGroup decorView = (ViewGroup) activity.getWindow().getDecorView();
                decorView.addView(fullscreenContainer, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                ));

                activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            }

            @Override
            public void onHideCustomView() {
                if (customView == null) return;

                activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);

                ViewGroup decorView = (ViewGroup) activity.getWindow().getDecorView();
                if (fullscreenContainer != null) {
                    decorView.removeView(fullscreenContainer);
                    fullscreenContainer = null;
                }

                customView = null;
                if (customViewCallback != null) {
                    customViewCallback.onCustomViewHidden();
                }
            }
        };

        binding.webViewPlayer.setWebChromeClient(customWebChromeClient);
    }

    public boolean handleBackPressed() {
        if (customView != null && customWebChromeClient != null) {
            customWebChromeClient.onHideCustomView();
            return true;
        }
        return false;
    }

    public boolean isInlineWebPlayerActive() {
        return isInlineWebPlayerActive;
    }

    public void resetMediaState() {
        loadedMediaKey = "";
        isInlineWebPlayerActive = false;
        isLocalVideoMode = false;
        isLocalVideoStarted = false;
        playbackPosition = 0L;
        if (player != null) {
            player.release();
            player = null;
        }
        binding.webViewPlayer.loadUrl("about:blank");
    }

    public void onStart(RecipeEntity currentRecipe) {
        if (currentRecipe != null && player == null && isLocalVideoStarted) {
            String videoPath = currentRecipe.getVideoPath();
            String source = currentRecipe.getVideoSource();
            if (videoPath != null && !videoPath.trim().isEmpty()
                    && !LinkParserUtil.SOURCE_YOUTUBE.equalsIgnoreCase(source)
                    && !LinkParserUtil.SOURCE_INSTAGRAM.equalsIgnoreCase(source)
                    && !videoPath.startsWith("http://") && !videoPath.startsWith("https://")) {
                initializePlayer(videoPath, false);
            }
        }
    }

    public void onResume() {
        binding.webViewPlayer.onResume();
    }

    public void onPause() {
        binding.webViewPlayer.onPause();
    }

    public void onStop(RecipeEntity currentRecipe) {
        if (player != null) {
            long newPos = player.getCurrentPosition();
            playbackPosition = newPos;
            if (currentRecipe != null
                    && Math.abs(newPos - currentRecipe.getVideoPlaybackPosition()) > 1000L
                    && callbacks != null) {
                callbacks.onSavePlaybackPosition(newPos);
            }
            player.release();
            player = null;
        }
    }

    public void destroy() {
        loadedMediaKey = "";
        if (player != null) {
            player.release();
            player = null;
        }
        ViewParent parent = binding.webViewPlayer.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(binding.webViewPlayer);
        }
        binding.webViewPlayer.loadUrl("about:blank");
        binding.webViewPlayer.destroy();
    }

    public void openExternalVideoLink(RecipeEntity currentRecipe) {
        if (currentRecipe == null) {
            Toast.makeText(activity, R.string.toast_no_valid_link, Toast.LENGTH_SHORT).show();
            return;
        }
        String normalized = LinkParserUtil.normalizeWebUrl(currentRecipe.getVideoPath());
        if (normalized.isEmpty()) {
            Toast.makeText(activity, R.string.toast_no_valid_link, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent;
            Uri parsed = Uri.parse(normalized);
            if ("file".equalsIgnoreCase(parsed.getScheme()) && parsed.getPath() != null) {
                File videoFile = new File(parsed.getPath());
                if (!videoFile.exists()) {
                    Toast.makeText(activity, R.string.toast_local_video_access_error, Toast.LENGTH_SHORT).show();
                    return;
                }
                Uri shareUri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".fileprovider", videoFile);
                intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(shareUri, "video/*");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else if ("content".equalsIgnoreCase(parsed.getScheme())) {
                intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(parsed, "video/*");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                intent = new Intent(Intent.ACTION_VIEW, parsed);
            }
            activity.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(activity, R.string.toast_no_valid_link, Toast.LENGTH_SHORT).show();
        }
    }

    @OptIn(markerClass = UnstableApi.class)
    public void toggleInlineWebPlayer(RecipeEntity currentRecipe) {
        if (activeVideoUrl.isEmpty()) return;

        if (isLocalVideoMode) {
            if (!isLocalVideoStarted) {
                isLocalVideoStarted = true;
                binding.imgRecipeHero.setVisibility(View.GONE);
                binding.layoutVideoPlayOverlay.setVisibility(View.GONE);
                binding.playerView.setVisibility(View.VISIBLE);
                if (player == null) {
                    initializePlayer(activeVideoUrl, true);
                } else {
                    player.setPlayWhenReady(true);
                    player.play();
                }
                binding.playerView.showController();
                binding.btnMediaPlayToggle.setText(R.string.action_pause_video);
            } else if (player != null) {
                if (player.isPlaying()) {
                    player.pause();
                    binding.btnMediaPlayToggle.setText(R.string.action_play_here);
                } else {
                    player.play();
                    binding.playerView.showController();
                    binding.btnMediaPlayToggle.setText(R.string.action_pause_video);
                }
            }
            return;
        }

        if (isInlineWebPlayerActive) {
            isInlineWebPlayerActive = false;
            binding.webViewPlayer.loadUrl("about:blank");
            binding.webViewPlayer.setVisibility(View.GONE);
            showCoverOverlayForSocialVideo();
            binding.btnMediaPlayToggle.setText(R.string.action_play_here);
            return;
        }

        if (LinkParserUtil.SOURCE_YOUTUBE.equalsIgnoreCase(activeEmbedSource)) {
            String videoId = LinkParserUtil.extractYouTubeId(activeVideoUrl);
            if (videoId != null) {
                isInlineWebPlayerActive = true;
                binding.imgRecipeHero.setVisibility(View.GONE);
                binding.layoutVideoPlayOverlay.setVisibility(View.GONE);
                binding.webViewPlayer.setVisibility(View.VISIBLE);
                String htmlData = LinkParserUtil.getYouTubeEmbedHtml(videoId);
                binding.webViewPlayer.loadDataWithBaseURL(LinkParserUtil.EMBED_APP_ORIGIN, htmlData, "text/html", "utf-8", null);
                binding.btnMediaPlayToggle.setText(R.string.action_show_cover);
            } else {
                openExternalVideoLink(currentRecipe);
            }
        } else if (LinkParserUtil.SOURCE_INSTAGRAM.equalsIgnoreCase(activeEmbedSource)) {
            String cleanUrl = LinkParserUtil.buildCleanInstagramPostUrl(activeVideoUrl);
            if (cleanUrl.startsWith("https://")) {
                isInlineWebPlayerActive = true;
                binding.imgRecipeHero.setVisibility(View.GONE);
                binding.layoutVideoPlayOverlay.setVisibility(View.GONE);
                binding.webViewPlayer.setVisibility(View.VISIBLE);
                String html = LinkParserUtil.getInstagramEmbedHtml(cleanUrl);
                binding.webViewPlayer.loadDataWithBaseURL("https://www.instagram.com", html, "text/html", "utf-8", null);
                binding.btnMediaPlayToggle.setText(R.string.action_show_cover);
            } else {
                openExternalVideoLink(currentRecipe);
            }
        }
    }

    public void handleVideoPlayback(RecipeEntity recipe) {
        String rawVideoPath = recipe.getVideoPath() != null ? recipe.getVideoPath().trim() : "";
        String videoPath = LinkParserUtil.normalizeWebUrl(rawVideoPath);
        String source = recipe.getVideoSource() != null ? recipe.getVideoSource().trim() : "";
        if ((source.isEmpty() || LinkParserUtil.SOURCE_LOCAL.equalsIgnoreCase(source))
                && (videoPath.startsWith("http://") || videoPath.startsWith("https://"))) {
            source = LinkParserUtil.detectSource(videoPath);
        }
        String thumbUrl = recipe.getThumbnailUrl() != null ? recipe.getThumbnailUrl().trim() : "";
        if (thumbUrl.isEmpty() && LinkParserUtil.SOURCE_YOUTUBE.equalsIgnoreCase(source)) {
            String derivedThumb = LinkParserUtil.getYouTubeThumbnailUrl(LinkParserUtil.extractYouTubeId(videoPath));
            if (derivedThumb != null) {
                thumbUrl = derivedThumb;
            }
        }

        String mediaKey = videoPath + "|" + source + "|" + thumbUrl;
        if (mediaKey.equals(loadedMediaKey)) {
            return;
        }
        loadedMediaKey = mediaKey;
        isInlineWebPlayerActive = false;
        isLocalVideoMode = false;
        isLocalVideoStarted = false;
        activeEmbedSource = source;
        activeVideoUrl = videoPath;
        activeThumbUrl = thumbUrl;

        if (videoPath.isEmpty()) {
            binding.playerView.setVisibility(View.GONE);
            binding.webViewPlayer.setVisibility(View.GONE);
            binding.layoutVideoPlayOverlay.setVisibility(View.GONE);
            binding.cardMediaBar.setVisibility(View.GONE);
            showHeroThumbnailOrHide(thumbUrl);
            return;
        }

        if (LinkParserUtil.SOURCE_YOUTUBE.equalsIgnoreCase(source)) {
            binding.playerView.setVisibility(View.GONE);
            binding.webViewPlayer.setVisibility(View.GONE);
            showCoverOverlayForSocialVideo();

            String videoId = LinkParserUtil.extractYouTubeId(videoPath);
            binding.cardMediaBar.setVisibility(View.VISIBLE);
            binding.txtMediaSourceLabel.setText(R.string.media_badge_youtube);
            binding.btnMediaPlayToggle.setText(R.string.action_play_here);
            binding.btnMediaPlayToggle.setVisibility(videoId != null ? View.VISIBLE : View.GONE);
            binding.btnMediaOpenApp.setText(R.string.action_open_in_youtube);
            binding.btnMediaOpenApp.setVisibility(View.VISIBLE);
        } else if (LinkParserUtil.SOURCE_INSTAGRAM.equalsIgnoreCase(source)) {
            binding.playerView.setVisibility(View.GONE);
            binding.webViewPlayer.setVisibility(View.GONE);
            showCoverOverlayForSocialVideo();

            binding.cardMediaBar.setVisibility(View.VISIBLE);
            binding.txtMediaSourceLabel.setText(R.string.media_badge_instagram);
            binding.btnMediaPlayToggle.setText(R.string.action_play_here);
            binding.btnMediaPlayToggle.setVisibility(videoPath.startsWith("https://") ? View.VISIBLE : View.GONE);
            binding.btnMediaOpenApp.setText(R.string.action_open_in_instagram);
            binding.btnMediaOpenApp.setVisibility(View.VISIBLE);
        } else if (videoPath.startsWith("http://") || videoPath.startsWith("https://")) {
            binding.playerView.setVisibility(View.GONE);
            binding.webViewPlayer.setVisibility(View.GONE);
            binding.layoutVideoPlayOverlay.setVisibility(View.GONE);
            showHeroThumbnailOrHide(thumbUrl);

            binding.cardMediaBar.setVisibility(View.VISIBLE);
            binding.txtMediaSourceLabel.setText(mediaBadgeResForSource(source));
            binding.btnMediaPlayToggle.setVisibility(View.GONE);
            binding.btnMediaOpenApp.setText(openActionResForSource(source));
            binding.btnMediaOpenApp.setVisibility(View.VISIBLE);
        } else {
            isLocalVideoMode = true;
            playbackPosition = recipe.getVideoPlaybackPosition();
            binding.playerView.setVisibility(View.GONE);
            binding.webViewPlayer.setVisibility(View.GONE);
            showCoverOverlayForSocialVideo();

            binding.cardMediaBar.setVisibility(View.VISIBLE);
            binding.txtMediaSourceLabel.setText(R.string.media_badge_local);
            binding.btnMediaPlayToggle.setText(R.string.action_play_here);
            binding.btnMediaPlayToggle.setVisibility(View.VISIBLE);
            binding.btnMediaOpenApp.setText(R.string.action_open_player);
            binding.btnMediaOpenApp.setVisibility(View.VISIBLE);
        }
    }

    private void showCoverOverlayForSocialVideo() {
        binding.videoContainer.setVisibility(View.VISIBLE);
        String previewSource = isLocalVideoMode ? activeVideoUrl : activeThumbUrl;
        if (previewSource != null && !previewSource.isEmpty()) {
            binding.imgRecipeHero.setVisibility(View.VISIBLE);
            if (isLocalVideoMode) {
                Glide.with(activity).load(Uri.parse(previewSource)).into(binding.imgRecipeHero);
            } else {
                Glide.with(activity).load(previewSource).into(binding.imgRecipeHero);
            }
        } else {
            binding.imgRecipeHero.setVisibility(View.GONE);
        }
        binding.layoutVideoPlayOverlay.setVisibility(View.VISIBLE);
        if (isLocalVideoMode) {
            binding.txtVideoOverlayHint.setText(R.string.hint_tap_to_play_local);
        } else if (LinkParserUtil.SOURCE_INSTAGRAM.equalsIgnoreCase(activeEmbedSource)) {
            binding.txtVideoOverlayHint.setText(R.string.hint_tap_to_play_instagram);
        } else {
            binding.txtVideoOverlayHint.setText(R.string.hint_tap_to_play_youtube);
        }
    }

    private void showHeroThumbnailOrHide(String thumbUrl) {
        if (thumbUrl != null && !thumbUrl.isEmpty()) {
            binding.videoContainer.setVisibility(View.VISIBLE);
            binding.imgRecipeHero.setVisibility(View.VISIBLE);
            Glide.with(activity).load(thumbUrl).into(binding.imgRecipeHero);
        } else {
            binding.imgRecipeHero.setVisibility(View.GONE);
            binding.videoContainer.setVisibility(View.GONE);
        }
    }

    @OptIn(markerClass = UnstableApi.class)
    private void initializePlayer(String videoUriString, boolean autoPlay) {
        if (player != null) {
            player.release();
            player = null;
        }

        try {
            Uri videoUri = Uri.parse(videoUriString);
            try {
                activity.grantUriPermission(activity.getPackageName(), videoUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }

            player = new ExoPlayer.Builder(activity).build();
            binding.playerView.setPlayer(player);

            player.addListener(new Player.Listener() {
                @Override
                public void onPlaybackStateChanged(int playbackState) {
                    if (callbacks != null) {
                        callbacks.onApplyKeepScreenOn();
                    }
                }

                @Override
                public void onIsPlayingChanged(boolean isPlaying) {
                    if (isLocalVideoMode) {
                        binding.btnMediaPlayToggle.setText(isPlaying ? R.string.action_pause_video : R.string.action_play_here);
                    }
                }

                @Override
                public void onPlayerError(@NonNull PlaybackException error) {
                    Log.e(TAG, "ExoPlayer Error: " + error.getMessage());
                    Toast.makeText(activity, R.string.toast_local_video_access_error, Toast.LENGTH_SHORT).show();
                }
            });

            MediaItem mediaItem = MediaItem.fromUri(videoUri);
            player.setMediaItem(mediaItem);
            player.seekTo(playbackPosition);
            player.prepare();
            player.setPlayWhenReady(autoPlay);
            if (isLocalVideoMode) {
                binding.btnMediaPlayToggle.setText(autoPlay ? R.string.action_pause_video : R.string.action_play_here);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error launching local video: " + e.getMessage());
            Toast.makeText(activity, R.string.toast_local_video_load_error, Toast.LENGTH_SHORT).show();
        }
    }

    static int mediaBadgeResForSource(String source) {
        if (LinkParserUtil.SOURCE_YOUTUBE.equalsIgnoreCase(source)) return R.string.media_badge_youtube;
        if (LinkParserUtil.SOURCE_INSTAGRAM.equalsIgnoreCase(source)) return R.string.media_badge_instagram;
        if (LinkParserUtil.SOURCE_TIKTOK.equalsIgnoreCase(source)) return R.string.media_badge_tiktok;
        if (LinkParserUtil.SOURCE_FACEBOOK.equalsIgnoreCase(source)) return R.string.media_badge_facebook;
        if (LinkParserUtil.SOURCE_X.equalsIgnoreCase(source)) return R.string.media_badge_x;
        if (LinkParserUtil.SOURCE_PINTEREST.equalsIgnoreCase(source)) return R.string.media_badge_pinterest;
        return R.string.media_badge_web;
    }

    static int openActionResForSource(String source) {
        if (LinkParserUtil.SOURCE_YOUTUBE.equalsIgnoreCase(source)) return R.string.action_open_in_youtube;
        if (LinkParserUtil.SOURCE_INSTAGRAM.equalsIgnoreCase(source)) return R.string.action_open_in_instagram;
        if (LinkParserUtil.SOURCE_TIKTOK.equalsIgnoreCase(source)) return R.string.action_open_in_tiktok;
        if (LinkParserUtil.SOURCE_FACEBOOK.equalsIgnoreCase(source)) return R.string.action_open_in_facebook;
        if (LinkParserUtil.SOURCE_X.equalsIgnoreCase(source)) return R.string.action_open_in_x;
        if (LinkParserUtil.SOURCE_PINTEREST.equalsIgnoreCase(source)) return R.string.action_open_in_pinterest;
        return R.string.action_open_link;
    }
}
