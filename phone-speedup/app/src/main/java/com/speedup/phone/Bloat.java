package com.speedup.phone;

/**
 * Pre-installed apps that run in the background and are safe to remove for the
 * current user ("pm uninstall -k --user 0"). Nothing here is needed for calls,
 * messages, the camera, the Play Store, updates or Samsung account features.
 * Every removal can be undone from the app (cmd package install-existing).
 */
final class Bloat {
    static final String[] PACKAGES = {
            // Samsung extras
            "com.samsung.android.app.spage",            // Samsung Free / Bixby Home panel
            "com.samsung.android.bixby.agent",          // Bixby Voice
            "com.samsung.android.bixby.wakeup",         // "Hi Bixby" listener
            "com.samsung.android.bixbyvision.framework",// Bixby Vision
            "com.samsung.android.visionintelligence",   // Bixby Vision
            "com.samsung.android.app.tips",             // Samsung Tips
            "com.samsung.sree",                         // Samsung Global Goals
            "com.samsung.android.arzone",               // AR Zone
            "com.samsung.android.aremoji",              // AR Emoji
            "com.samsung.android.aremojieditor",        // AR Emoji editor
            "com.samsung.android.ardrawing",            // AR Doodle
            "com.samsung.android.livestickers",         // Live stickers
            "com.samsung.android.kidsinstaller",        // Samsung Kids installer
            "com.samsung.android.ipsgeofence",          // Samsung Visit In
            "com.samsung.android.mateagent",            // Galaxy Friends
            "com.diotek.sec.lookup.dictionary",         // Dictionary
            "de.axelspringer.yana.zeropage",            // upday news
            "flipboard.boxer.app",                      // Flipboard Briefing
            // Facebook background services (the Facebook app itself is kept)
            "com.facebook.appmanager",
            "com.facebook.services",
            "com.facebook.system",
    };

    private Bloat() {}
}
