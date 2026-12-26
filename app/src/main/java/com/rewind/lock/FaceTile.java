package com.rewind.lock;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/** A small picture of one clock face for the settings grid. */
final class FaceTile extends View {
    private final ClockArt art = new ClockArt();
    private final Look look = new Look();

    FaceTile(Context context, int face) {
        super(context);
        look.face = face;
        look.color = 0xFFFFFFFF;
        look.echo = true;
        look.size = 1;
        look.thickness = 3.1f;
        look.x = 0;
        look.y = 0;
        art.setLook(context, look);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = art.width("10.09"), h = art.height();
        // room for the echo under the digits and the bells on the alarm clock
        float above = look.face == ClockArt.ALARM ? h * 0.22f : 0;
        float below = look.face == 0 ? 50 : look.face == ClockArt.STACKED ? 140
                : look.face == ClockArt.ALARM ? h * 0.08f : 0;
        float k = 0.92f * Math.min(getWidth() / w, getHeight() / (h + above + below));
        c.translate((getWidth() - w * k) / 2, (getHeight() - (h + above + below) * k) / 2 + above * k);
        c.scale(k, k);
        art.draw(c, "10.09", "10.09", 1, 0, false);
    }
}
