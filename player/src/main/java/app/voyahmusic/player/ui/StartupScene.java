package app.voyahmusic.player.ui;

import android.graphics.Canvas;

/** Supplies artwork and player placement to the shared launch animation. */
interface StartupScene {
    float durationMillis();
    void layout(int width, int height);
    float recordX();
    float recordY();
    float contentScale(float time, boolean returning);
    void draw(Canvas canvas, float time, boolean returning);
}
