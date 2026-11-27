package com.wco_fun.wco_wrapper;

import android.app.UiModeManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;

import androidx.browser.customtabs.CustomTabsIntent;

/**
 * Opens a URL. Uses Chrome Custom Tabs on phones and the in-app PlayerActivity
 * on Android TV / Google TV (which usually ships without a browser).
 */
public final class WebLauncher {
    private WebLauncher() {}

    public static boolean isTv(Context ctx) {
        UiModeManager uiMode = (UiModeManager) ctx.getSystemService(Context.UI_MODE_SERVICE);
        if (uiMode != null && uiMode.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) {
            return true;
        }
        PackageManager pm = ctx.getPackageManager();
        return pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
                || !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN);
    }

    public static void open(Context ctx, String url) {
        if (!isTv(ctx)) {
            try {
                new CustomTabsIntent.Builder().build().launchUrl(ctx, Uri.parse(url));
                return;
            } catch (ActivityNotFoundException ignored) {
                // no browser installed, fall through to the in-app player
            }
        }
        Intent intent = new Intent(ctx, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_URL, url);
        ctx.startActivity(intent);
    }
}
