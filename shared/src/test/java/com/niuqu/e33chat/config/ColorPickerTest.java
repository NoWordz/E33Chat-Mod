package com.niuqu.e33chat.config;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ColorPickerTest {
    @Test void changesStayLocalUntilAccepted() {
        var edits = new ArrayList<String>();
        var picker = new ColorPicker("", 0xff123456, edits::add);
        var b = ColorPicker.bounds(480, 270);
        picker.paste("ff0088");
        picker.paste("#ff0088ff");
        assertEquals("#FF0088", picker.hex());
        assertEquals(ColorPicker.Result.CANCEL, picker.click(b, 0, 0));
        assertTrue(edits.isEmpty());
        picker.accept();
        assertEquals(java.util.List.of("#FF0088"), edits);
    }

    @Test void narrowPickerCapturesAndReleasesTheDrag() {
        var b = ColorPicker.bounds(150, 120);
        var picker = new ColorPicker("", 0xff000000, value -> fail());
        picker.click(b, b.left(), b.top());
        assertEquals("#FFFFFF", picker.hex());
        picker.drag(b, 300, -20);
        assertEquals("#FF0000", picker.hex());
        picker.release();
        picker.drag(b, 10, 200);
        assertEquals("#FF0000", picker.hex());
        picker.click(b, b.chipX(7)+2, b.chipY()+3);
        assertEquals("#1E90FF", picker.hex());
        assertEquals(ColorPicker.Result.ACCEPT, picker.click(b, b.right()-2, b.buttonY()+4));
    }

    @Test void defaultBubblePageFitsSixControlsAndPreview() {
        var page = ConfigLayout.centered(480, 270);
        assertTrue(page.treeTop()+page.previewHeight()+6*page.rowHeight() <= page.viewBottom());
    }

    @Test void navigationAndPreviewFollowThePaneInsets() {
        for (int width : new int[]{320, 466}) {
            var layout = ConfigLayout.centered(width, 300);
            assertEquals(ConfigLayout.PAD, layout.treeLeft() - layout.panelLeft());
            assertEquals(ConfigLayout.PAD, layout.navRight() - layout.treeLeft() - layout.treeWidth());
            assertEquals(ConfigLayout.PAD, layout.treeTop() - layout.panelTop());
            assertEquals(layout.panelRight() - ConfigLayout.PAD,
                    layout.contentLeft() + ConfigLayout.PAD + layout.previewWidth());
            for (int preference = 0; preference <= 30; preference++) {
                assertEquals(Math.max(0f, layout.paneRadius(preference) - ConfigLayout.PAD), layout.rowRadius(preference));
                assertTrue(layout.rowRadius(preference) <= layout.categoryHeight() / 2f);
            }
            assertEquals(6f, layout.rowRadius(30));
        }
    }

    @Test void compactWindowFitsNavigationAndFirstControl() {
        var layout = ConfigLayout.centered(350, 165);
        int available = layout.viewBottom() - layout.treeTop();
        assertTrue(SettingsPages.ALL.size() * layout.categoryHeight() <= available);
        assertTrue(layout.previewHeight() + 28 + layout.rowHeight() <= available);
    }

    @Test void scaleLabelsUsePixelsPerUnit() {
        assertEquals("1.5x", ConfigLayout.display("e33chat.config.ui_scale", 75));
        assertEquals("4x", ConfigLayout.display("e33chat.config.ui_scale", 200));
        assertEquals("5x", ConfigLayout.display("e33chat.config.ui_scale", 250));
    }

    @Test void eachSettingHasOneHome() {
        var keys = new java.util.HashSet<String>();
        for (var page : SettingsPages.ALL)
            for (var section : page.sections())
                for (String key : section.keys()) assertTrue(keys.add(key), key);
        for (var tab : SettingsPages.NOTIFICATIONS)
            for (String key : tab) assertTrue(keys.add(key), key);
        assertEquals(58, keys.size());
        for (String key : java.util.List.of("glass", "chrome_opacity", "popup_opacity", "control_opacity",
                "rail_opacity", "card_opacity")) assertFalse(keys.contains(key), key);
        assertTrue(keys.containsAll(java.util.List.of("panel_opacity", "panel_bg_opacity", "banner_opacity")));
        assertTrue(SettingsPages.NOTIFICATIONS.get(SettingsPages.TABS.indexOf("banners")).contains("banner_anim_style"));
        var fallback = new SettingsPages.Visibility(false, false, true, true, true);
        for (String key : java.util.List.of("blur_enabled", "blur_strength", "panel_opacity"))
            assertTrue(fallback.shows(key), key);
        var picture = new SettingsPages.Visibility(false, true, true, true, true);
        assertTrue(picture.shows("panel_bg_brightness"));
        for (String key : java.util.List.of("blur_enabled", "blur_strength", "panel_opacity"))
            assertFalse(picture.shows(key), key);
        var hidden = new SettingsPages.Visibility(true, false, false, false, false);
        for (String key : java.util.List.of("panel_width", "panel_bg_brightness", "panel_bg_opacity",
                "blur_strength", "hud_icon_x", "hud_icon_y", "history_retention")) assertFalse(hidden.shows(key), key);
    }
}
