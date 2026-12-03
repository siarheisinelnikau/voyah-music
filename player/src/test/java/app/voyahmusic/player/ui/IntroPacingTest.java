package app.voyahmusic.player.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class IntroPacingTest {
    private static final long FRAME = 16_666_667L;

    @Test public void easingStartsAndEndsInPlaceAndStandardNeverOvershoots() {
        for (IntroPacing.Easing easing : new IntroPacing.Easing[] {
                IntroPacing.Easing.STANDARD, IntroPacing.Easing.DECELERATE, IntroPacing.Easing.SPRING,
                IntroPacing.Easing.BACK, IntroPacing.Easing.ACCELERATE}) {
            assertEquals(0f, easing.at(0f), 0f);
            assertEquals(1f, easing.at(1f), 0f);
            assertEquals(0f, easing.at(-1f), 0f);
            assertEquals(1f, easing.at(2f), 0f);
        }
        float previous = 0f;
        for (int step = 1; step <= 100; step++) {
            float value = IntroPacing.Easing.STANDARD.at(step / 100f);
            assertTrue(value >= previous);
            assertTrue(value <= 1f);
            previous = value;
        }
        assertEquals(.5f, new IntroPacing.Easing(.25f, .25f, .75f, .75f).at(.5f), 1e-4f);
    }

    @Test public void overshootingCurvesPeakOnceAndSettle() {
        assertPeak(IntroPacing.Easing.SPRING, 1.005f, 1.02f);
        assertPeak(IntroPacing.Easing.BACK, 1.07f, 1.13f);
    }

    private static void assertPeak(IntroPacing.Easing easing, float low, float high) {
        float peak = 0f;
        int peakStep = 0;
        for (int step = 0; step <= 200; step++) {
            float value = easing.at(step / 200f);
            if (value > peak) {
                peak = value;
                peakStep = step;
            }
        }
        assertTrue(peak > low);
        assertTrue(peak < high);
        // After the peak the curve only falls back toward its end.
        for (int step = peakStep + 1; step <= 200; step++) assertTrue(easing.at(step / 200f) <= peak);
    }

    @Test public void theFirstStartAndEveryReturnFromOutsideTheAppAreArrivals() {
        IntroPacing.Arrivals arrivals = new IntroPacing.Arrivals();
        assertTrue(arrivals.onStart());
        // Another app or the home screen covers the activity.
        arrivals.onStop(false);
        assertTrue(arrivals.onStart());
        arrivals.onStop(false);
        assertTrue(arrivals.onStart());
        // A start without a stop in between brings nothing back.
        assertFalse(arrivals.onStart());
    }

    @Test public void configurationChangesAndOwnScreensAreNotArrivals() {
        IntroPacing.Arrivals arrivals = new IntroPacing.Arrivals();
        assertTrue(arrivals.onStart());
        arrivals.onStop(true);
        assertFalse(arrivals.onStart());
        arrivals.handOff();
        arrivals.onStop(false);
        assertFalse(arrivals.onStart());
        // The hand-off covers one visit only; leaving for the home screen afterwards counts again.
        arrivals.onStop(false);
        assertTrue(arrivals.onStart());
    }

    @Test public void accelerateLeavesFasterThanItStarts() {
        float early = IntroPacing.Easing.ACCELERATE.at(.25f);
        float late = 1f - IntroPacing.Easing.ACCELERATE.at(.75f);
        assertTrue(early < .25f);
        assertTrue(late < .75f - .25f);
        float previous = 0f;
        for (int step = 1; step <= 100; step++) {
            float value = IntroPacing.Easing.ACCELERATE.at(step / 100f);
            assertTrue(value >= previous);
            previous = value;
        }
    }

    @Test public void spanClampsToTheStage() {
        assertEquals(0f, IntroPacing.span(100f, 200f, 300f), 0f);
        assertEquals(.5f, IntroPacing.span(250f, 200f, 300f), 1e-6f);
        assertEquals(1f, IntroPacing.span(400f, 200f, 300f), 0f);
        assertEquals(1f, IntroPacing.span(300f, 300f, 300f), 0f);
    }

    @Test public void settleWaitsForSteadyFramesAndRestartsAfterAStall() {
        IntroPacing.Settle settle = new IntroPacing.Settle(FRAME, 3);
        long time = 0L;
        assertFalse(settle.onFrame(time));
        assertFalse(settle.onFrame(time += FRAME));
        assertFalse(settle.onFrame(time += 2 * FRAME));
        assertFalse(settle.onFrame(time += 6 * FRAME));
        assertFalse(settle.onFrame(time += FRAME));
        assertFalse(settle.onFrame(time += FRAME));
        assertTrue(settle.onFrame(time + FRAME));
    }

    @Test public void clockTurnsAStallIntoAShortPause() {
        IntroPacing.Clock clock = new IntroPacing.Clock(FRAME, 3_000_000_000L);
        assertEquals(0L, clock.onFrame(5_000L));
        assertEquals(FRAME, clock.onFrame(5_000L + FRAME));
        // Half a second without frames moves the intro on by two frames only.
        assertEquals(3 * FRAME, clock.onFrame(5_000L + FRAME + 500_000_000L));
    }

    @Test public void clockNeverFallsMoreThanHalfThePlanBehind() {
        long planned = 1_000_000_000L;
        IntroPacing.Clock clock = new IntroPacing.Clock(FRAME, planned);
        clock.onFrame(0L);
        long intro = 0L;
        for (long time = 100_000_000L; time <= 2_000_000_000L; time += 100_000_000L) intro = clock.onFrame(time);
        assertEquals(2_000_000_000L - planned / 2, intro);
    }

    @Test public void theOpeningStartsAfterNeedleContactAndRevealsTheWholePlayer() {
        float release = MusicIntroScene.RELEASE;
        float end = MusicIntroScene.END;
        assertTrue(MusicIntroScene.NEEDLE_CONTACT + 500f < release);
        assertTrue(end - release >= 500f);
        assertTrue(end >= 1_600f && end <= 2_200f);
        assertEquals(0f, MusicIntroScene.opening(release - 20f), 0f);
        assertEquals(.5f, MusicIntroScene.opening((release + end) / 2f), 1e-6f);
        assertEquals(1f, MusicIntroScene.opening(end), 0f);
    }
}
