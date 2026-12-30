package com.niuqu.e33chat.chat.notification;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NotificationSoundGateTest {
    @Test void firstSoundPlaysAndBurstsRespectTwoSecondCooldown() {
        int[] plays = {0};
        Runnable sound = () -> plays[0]++;
        assertTrue(NotificationSoundGate.tryPlay(10000, sound));
        assertFalse(NotificationSoundGate.tryPlay(11999, sound));
        assertTrue(NotificationSoundGate.tryPlay(12000, sound));
        assertEquals(2, plays[0]);
    }
}
