package io.github.kelebao.colorosclockseconds.hook;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

/** vc473: structural exclusion rules must be generic, not tied to one phone model. */
public class StatusIconExclusionsTest {

    @Test
    public void plainNotificationTitleIsExcludedByAncestor() {
        assertTrue(StatusIconExclusions.shouldExcludePanelLeaf(
                "android.widget.TextView", "ClockSeconds notice",
                Arrays.asList("NotificationRow", "NotificationStackScrollLayout"),
                false, false));
    }

    @Test
    public void shadeRootAloneDoesNotExcludeRealStatusIcon() {
        assertFalse(StatusIconExclusions.shouldExcludePanelLeaf(
                "StatusBarIconView wifi",
                "",
                Arrays.asList("com.android.systemui.statusbar.StatusBarIconView",
                        "NotificationShadeWindowView", "quick_qs_status_icons"),
                true, false));
    }

    @Test
    public void quickSettingsTileIsExcludedEvenInsideNamedStatusRow() {
        assertTrue(StatusIconExclusions.shouldExcludePanelLeaf(
                "ImageView bluetooth_tile_icon", "Bluetooth",
                Arrays.asList("qs_tile_container", "quick_qs_status_icons"),
                true, false));
    }

    @Test
    public void genericInteractiveControlIsExcluded() {
        assertTrue(StatusIconExclusions.shouldExcludePanelLeaf(
                "android.widget.Switch flashlight", "Flashlight",
                Collections.<String>emptyList(), false, true));
    }

    @Test
    public void chromeStillExcludedWithoutInteractiveFlag() {
        assertTrue(StatusIconExclusions.hasChromeName("operator_name"));
        assertTrue(StatusIconExclusions.hasChromeName("ongoingActivityChip"));
        assertFalse(StatusIconExclusions.hasChromeName("wifi_icon"));
    }

    @Test
    public void tileNamesCoverCommonRomVariants() {
        assertTrue(StatusIconExclusions.hasTileName("qs_tile_container"));
        assertTrue(StatusIconExclusions.hasTileName("QSTileView"));
        assertTrue(StatusIconExclusions.hasTileName("control_center_panel"));
        assertFalse(StatusIconExclusions.hasTileName("quick_qs_status_icons"));
    }
}
