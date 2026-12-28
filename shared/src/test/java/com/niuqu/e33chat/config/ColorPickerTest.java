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
}
