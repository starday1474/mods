package dev.goddessrpg.compat.epicfight;

import static dev.goddessrpg.compat.epicfight.BowPractice.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class BowPracticeTest {
    @Test
    void eitherThumbButtonCanArriveFirst() {
        for (int first : new int[]{READY, SPECIAL}) {
            var input = new BowPractice();
            assertNull(input.selectMove(1, first, first));
            assertEquals("pierce_stance", input.selectMove(2, READY | SPECIAL, (READY | SPECIAL) ^ first));
            assertNull(input.selectMove(3, 0, 0));
        }
    }

    @Test
    void powerConsumesReleaseAndDoesNotChangePartnerInput() {
        var first = new BowPractice();
        var second = new BowPractice();
        assertNull(first.selectMove(1, SHOOT, SHOOT));
        assertNull(first.selectMove(2, SHOOT | SPECIAL, SPECIAL));
        assertNull(second.selectMove(2, SPECIAL, SPECIAL));
        assertEquals("power_shot", first.selectMove(3, 0, 0));
        assertEquals("quick_shot", second.selectMove(3, 0, 0));
        assertNull(first.selectMove(4, 0, 0));
    }

    @Test
    void fullChargeAloneDoesNotMakeTheFirstShotAFollowUp() {
        var input = new BowPractice();
        for (int tick = 1; tick <= 45; tick++) {
            assertNull(input.selectMove(tick, SHOOT, tick == 1 ? SHOOT : 0));
        }
        assertEquals("charge_shot", input.selectMove(46, 0, 0));
    }

    @Test
    void toggleAimBuildsLevelsAndFocusStreakWithoutReset() {
        var input = new BowPractice();
        // Enter toggle aim: starts at Lv.1.
        assertNull(input.selectMove(1, AIM, AIM));
        assertEquals(1, input.chargeLevel());
        assertEquals(0, input.streakCount());

        // Tap shots while keeping AIM on climb Lv.1 -> 2 -> 3 -> 4, then Streak 1 -> 2 -> 3 -> 4.
        int t = 2;
        String[] expectedMoves = {"charge_shot", "follow_shot", "follow_shot", "follow_shot", "follow_shot", "follow_shot", "follow_shot"};
        int[] expectedLevels = {2, 3, 4, 4, 4, 4, 4};
        int[] expectedStreaks = {0, 0, 0, 1, 2, 3, 4};
        for (int i = 0; i < expectedMoves.length; i++) {
            assertNull(input.selectMove(t, AIM | SHOOT, SHOOT));
            assertEquals(expectedMoves[i], input.selectMove(t + 1, AIM, 0));
            assertEquals(expectedLevels[i], input.chargeLevel(), "step " + i);
            assertEquals(expectedStreaks[i], input.streakCount(), "streak step " + i);
            t += 20;
        }

        // Pressing shoot at Lv.4 must NOT reset back to Lv.1.
        assertNull(input.selectMove(t, AIM | SHOOT, SHOOT));
        assertEquals(4, input.chargeLevel());
        assertEquals("follow_shot", input.selectMove(t + 1, AIM, 0));
        assertEquals(4, input.streakCount()); // capped at 4

        // Toggle aim OFF resets charge and streak immediately.
        assertNull(input.selectMove(t + 30, 0, AIM));
        assertEquals(0, input.chargeLevel());
        assertEquals(0, input.streakCount());
    }

    @Test
    void idleDecayStepsDownWhileAimRemainsOn() {
        var input = new BowPractice();
        input.selectMove(1, AIM, AIM);
        int t = 2;
        for (int i = 0; i < 4; i++) {
            input.selectMove(t, AIM | SHOOT, SHOOT);
            input.selectMove(t + 1, AIM, 0);
            t += 20;
        }
        assertEquals(4, input.chargeLevel());
        assertEquals(1, input.streakCount());

        // Right after last shot (t=63), wait past unlock + MAINTAIN_TICKS (70).
        int decayAt = t - 19 + 10 + MAINTAIN_TICKS; // conservative idle point
        assertTrue(input.remainingMaintainPct(t - 10) > 0);
        input.selectMove(decayAt, AIM, 0);
        assertEquals(3, input.chargeLevel());
        assertEquals(0, input.streakCount());

        input.selectMove(decayAt + DECAY_STEP_TICKS + 1, AIM, 0);
        assertEquals(2, input.chargeLevel());

        input.selectMove(decayAt + DECAY_STEP_TICKS * 2 + 2, AIM, 0);
        assertEquals(1, input.chargeLevel());

        // Remains at Lv.1 while aim toggle stays active.
        input.selectMove(decayAt + DECAY_STEP_TICKS * 5, AIM, 0);
        assertEquals(1, input.chargeLevel());
    }

    @Test
    void specialStepsPierceAndSkillPreserveMaintainedLevel() {
        var input = new BowPractice();
        input.selectMove(1, AIM, AIM);
        int t = 2;
        for (int i = 0; i < 3; i++) {
            input.selectMove(t, AIM | SHOOT, SHOOT);
            input.selectMove(t + 1, AIM, 0);
            t += 20;
        }
        assertEquals(4, input.chargeLevel());

        // Side step at Lv.4 builds streak.
        assertEquals("charge_step_left", input.selectMove(t, AIM, LEFT));
        assertEquals(4, input.chargeLevel());
        assertEquals(1, input.streakCount());

        // Power shot -> power finish preserves Lv.4 and climbs streak.
        t += 20;
        assertNull(input.selectMove(t, AIM | SPECIAL, SPECIAL));
        assertEquals("power_shot", input.selectMove(t + 1, AIM, 0));
        assertEquals(4, input.chargeLevel());
        assertEquals(2, input.streakCount());

        t += 20;
        assertNull(input.selectMove(t, AIM | READY, READY));
        assertEquals("power_finish", input.selectMove(t + 1, AIM, 0));
        assertEquals(4, input.chargeLevel());
        assertEquals(3, input.streakCount());

        // Pierce stance preserves Lv.4 and climbs streak to 4.
        t += 25;
        assertNull(input.selectMove(t, AIM | SPECIAL, SPECIAL));
        assertEquals("pierce_stance", input.selectMove(t + 1, AIM | SPECIAL | READY, READY));
        assertEquals(4, input.chargeLevel());
        assertEquals(4, input.streakCount());

        // Bow skill (K) while aiming preserves Lv.4 and streak.
        t += 30;
        assertEquals("skill", input.selectMove(t, AIM, ABILITY));
        assertEquals(4, input.chargeLevel());
        assertEquals(4, input.streakCount());
    }

    @Test
    void releaseAndDirectionalStepsSelectDistinctClips() {
        var input = new BowPractice();
        assertEquals("charge_shot", input.selectMove(1, 0, SHOOT));
        assertEquals("charge_step_left", input.selectMove(10, AIM, LEFT));
        assertEquals("charge_step", input.selectMove(22, AIM, RIGHT));
        assertEquals("charge_step_forward", input.selectMove(34, AIM, FRONT));
        assertEquals("charge_step_back", input.selectMove(44, AIM, BACK));
    }

    @Test
    void chargeNeedsContinuousHoldAndCapsAtFour() {
        var input = new BowPractice();
        for (int tick = 1; tick <= 12; tick++) {
            input.selectMove(tick, 0, SHOOT);
            assertTrue(input.chargeLevel() <= 1);
        }
        for (int i = 0; i < 45; i++) {
            input.selectMove(20 + i, SHOOT, i == 0 ? SHOOT : 0);
            assertEquals(Math.min(4, 1 + i / 12), input.chargeLevel());
        }
        input.selectMove(65, SHOOT | SPECIAL, SPECIAL);
        assertEquals("power_shot", input.selectMove(66, AIM, 0));
        assertEquals(4, input.chargeLevel());
    }

    @Test
    void aimAloneNeverFiresAndSkillHasItsOwnClip() {
        var input = new BowPractice();
        for (int i = 1; i <= 30; i++) assertNull(input.selectMove(i, AIM, i == 1 ? AIM : 0));
        assertEquals(1, input.chargeLevel());
        assertNull(input.selectMove(31, 0, 0));
        assertEquals(0, input.chargeLevel());
        assertEquals("skill", input.selectMove(32, 0, ABILITY));
    }

    @Test
    void spreadWidenedByThirtyPercentAndCountsUnchanged() {
        assertEquals(5.2, SPREAD_STEP_DEG, 1e-9);
        assertEquals(-15.6, spreadAngleDegrees(0, 7), 1e-9);
        assertEquals(0.0, spreadAngleDegrees(3, 7), 1e-9);
        assertEquals(15.6, spreadAngleDegrees(6, 7), 1e-9);
        assertEquals(31.2, spreadAngleDegrees(6, 7) - spreadAngleDegrees(0, 7), 1e-9);

        assertEquals(5, arrows("archer_quick_shot", 0));
        for (int level = 1; level <= 4; level++) {
            assertEquals(3 + level, arrows("archer_power_shot", level));
            assertEquals(3 + level, arrows("archer_power_finish", level));
            assertEquals(1, arrows("archer_charge_shot", level));
        }
    }

    @Test
    void steepRetentionDamageTable() {
        assertEquals(3.5F, damage("archer_charge_shot", 0, 0), 1e-4F);
        assertEquals(4.5F, damage("archer_charge_shot", 1, 0), 1e-4F);
        assertEquals(6.5F, damage("archer_charge_shot", 2, 0), 1e-4F);
        assertEquals(9.5F, damage("archer_charge_shot", 3, 0), 1e-4F);
        assertEquals(13.0F, damage("archer_charge_shot", 4, 0), 1e-4F);
        assertEquals(13.0F * 1.32F, damage("archer_charge_shot", 4, 4), 1e-4F);

        assertEquals(1.8F, damage("archer_quick_shot", 0, 0), 1e-4F);
        assertEquals(2.0F, damage("archer_power_shot", 1, 0), 1e-4F);
        assertEquals(2.7F, damage("archer_power_shot", 2, 0), 1e-4F);
        assertEquals(3.5F, damage("archer_power_shot", 3, 0), 1e-4F);
        assertEquals(4.5F, damage("archer_power_shot", 4, 0), 1e-4F);
        assertEquals(4.5F * 1.32F, damage("archer_power_finish", 4, 4), 1e-4F);
        assertEquals(13.0F * 1.75F, damage("archer_pierce_stance", 4, 0), 1e-4F);
        assertEquals(13.0F * 1.32F * 1.75F, damage("archer_pierce_stance", 4, 4), 1e-4F);
    }
}
