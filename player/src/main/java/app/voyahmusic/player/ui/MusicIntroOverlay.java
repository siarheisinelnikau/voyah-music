package app.voyahmusic.player.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/** Connects Activity visits and Android animation settings to the intro view. */
final class MusicIntroOverlay {
    private static final String DEBUG_PHASE = "intro_millis";
    private static final Object TAG = new Object();
    private static final IntroPacing.Arrivals ARRIVALS = new IntroPacing.Arrivals();
    private static boolean interrupted;

    private MusicIntroOverlay() {}

    static void onStart(Activity activity, boolean enabled, boolean large) {
        boolean arrived = ARRIVALS.onStart();
        float held = heldMillis(activity);
        if (held < 0f && (!arrived || !enabled || !ValueAnimator.areAnimatorsEnabled())) return;
        float scale = Settings.Global.getFloat(activity.getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        if (held < 0f && scale <= 0f) return;

        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        dismiss(activity);

        // A task snapshot can show the previous view. Head units and new windows use the launch background.
        boolean veiled = held < 0f && decor.isAttachedToWindow() && !interrupted
                && !activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE);
        interrupted = false;
        StartupScene scene = large ? new MusicIntroScene(activity) : new ClassicMusicIntroScene(activity);
        MusicIntro intro = new MusicIntro(activity, activity.findViewById(android.R.id.content),
                Math.max(scale, .01f), held, veiled, scene, wasInterrupted -> interrupted = wasInterrupted);
        intro.setTag(TAG);
        decor.addView(intro, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    static boolean dismiss(Activity activity) {
        View decor = activity.getWindow().peekDecorView();
        if (decor == null || !(decor.findViewWithTag(TAG) instanceof MusicIntro intro)) return false;
        intro.finish();
        return true;
    }

    static void onStop(Activity activity) {
        ARRIVALS.onStop(activity.isChangingConfigurations());
    }

    static void onOwnScreenOpened() {
        ARRIVALS.handOff();
    }

    private static float heldMillis(Activity activity) {
        boolean debuggable = (activity.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        Intent intent = activity.getIntent();
        return debuggable && intent != null ? intent.getFloatExtra(DEBUG_PHASE, -1f) : -1f;
    }
}
