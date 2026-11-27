package io.github.kelebao.colorosclockseconds.hook;

import java.util.Locale;

/**
 * vc473: pure, platform-independent exclusion rules for the status-icon row collector.
 * No phone model, no icon-name whitelist: only structural names and UI-control types.
 */
public final class StatusIconExclusions {
    private static final String[] NOTIFICATION_NAMES = {
            "notificationicon", "notificationarea", "notificationcontainer",
            "notificationrow", "notificationview", "notificationbubble",
            "notification_stack", "notificationstack", "notificationheader"
    };
    private static final String[] TILE_NAMES = {
            "qs_tile", "qstile", "tile_container", "tilecontainer",
            "quicksetting", "controlcenter", "control_center"
    };
    private static final String[] CHROME_NAMES = {
            "cutout", "operatorname", "operator_name", "ongoingactivitychip",
            "chronometer", "progressbar", "space"
    };

    private StatusIconExclusions() { }

    private static boolean containsAny(String value, String[] needles) {
        if (value == null || value.isEmpty()) return false;
        String lower = value.toLowerCase(Locale.ROOT);
        for (String needle : needles) {
            if (lower.contains(needle)) return true;
        }
        return false;
    }

    /** Notification content must never join the system icon row, whatever View class it uses. */
    public static boolean hasNotificationName(String s) {
        if (s == null || s.isEmpty()) return false;
        String lower = s.toLowerCase(Locale.ROOT);
        // The root shade window contains the whole status bar; it cannot disqualify icons.
        if (lower.contains("notificationshade")) return false;
        if (containsAny(lower, NOTIFICATION_NAMES)) return true;
        return lower.equals("notification") || lower.contains("notification_");
    }

    /** Quick-settings / control-centre tiles are interactive content, not status icons. */
    public static boolean hasTileName(String s) {
        return containsAny(s, TILE_NAMES);
    }

    /** Non-icon chrome that may sit in the same top band. */
    public static boolean hasChromeName(String s) {
        return containsAny(s, CHROME_NAMES);
    }

    public static boolean hasNonIconIdentity(String s) {
        return hasNotificationName(s) || hasTileName(s) || hasChromeName(s);
    }

    /**
     * Full context check used by the collector. A confirmed SystemUI status-row child keeps
     * its status-icon status, but a quick-setting tile or an interactive control is excluded
     * even when its ancestor looks like a status row container.
     */
    public static boolean shouldExcludePanelLeaf(String ownIdentity, String contentDescription,
                                                  Iterable<String> ancestorIdentities,
                                                  boolean systemRowChild, boolean interactiveControl) {
        if (hasNonIconIdentity(ownIdentity) || hasNonIconIdentity(contentDescription)) return true;
        if (ancestorIdentities != null) {
            for (String ancestor : ancestorIdentities) {
                if (hasNonIconIdentity(ancestor)) return true;
            }
        }
        if (interactiveControl) return true;
        return !systemRowChild && hasNotificationName(ownIdentity);
    }
}
