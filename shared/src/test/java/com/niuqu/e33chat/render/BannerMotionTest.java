package com.niuqu.e33chat.render;

import org.junit.jupiter.api.Test;
import static com.niuqu.e33chat.render.AnimationStyle.*;
import static org.junit.jupiter.api.Assertions.*;

class BannerMotionTest {
    @Test void matchesClassicTimingsAndCurves() {
        var settled = new BannerMotion.Frame(10, 1, 1);
        assertEquals(settled, BannerMotion.enter(NONE, 0, 10, 36));
        assertEquals(settled, BannerMotion.enter(SLIDE, 250, 10, 36));
        assertEquals(.5f, BannerMotion.enter(SLIDE, 75, 10, 36).alpha(), .0001f);
        assertEquals(17.65711f, BannerMotion.enter(SLIDE, 125, 10, 36).y(), .0001f);
        assertEquals(new BannerMotion.Frame(10, 1, .75f), BannerMotion.enter(FADE, 125, 10, 36));
        assertEquals(.8f, BannerMotion.enter(ZOOM, 0, 10, 36).scale(), .0001f);
        assertTrue(BannerMotion.enter(ZOOM, 125, 10, 36).scale() > 1);
        assertEquals(new BannerMotion.Frame(18, .75f, 1), BannerMotion.push(200, 0, 1, 18, .75f));
        assertEquals(15.75f, BannerMotion.push(100, 0, 1, 18, .75f).y());
    }

    @Test void exitsIn150msFromCurrentStackPosition() {
        assertEquals(new BannerMotion.Frame(1, 1, .75f), BannerMotion.exit(SLIDE, 75, 10, 1, 36));
        assertEquals(new BannerMotion.Frame(10, 1, .75f), BannerMotion.exit(FADE, 75, 10, 1, 36));
        assertEquals(.75f, BannerMotion.exit(ZOOM, 75, 10, 1, 36).scale());
        assertEquals(0, BannerMotion.exit(NONE, 0, 10, 1, 36).alpha());
        for (var style : AnimationStyle.values()) assertEquals(0, BannerMotion.exit(style, 150, 10, 1, 36).alpha());
    }
}
