package io.github.yuan98724.vpnicongreen;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.MotionEvent;
import android.view.View;
import java.util.function.IntConsumer;

/** Circular hue/saturation control. Brightness is independent, including at black. */
final class ColorWheel extends View {
    private final float[] hsv = new float[3];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final IntConsumer changed;
    private float cx, cy, radius;
    private Shader hue, saturation;

    ColorWheel(Context context, int initial, IntConsumer callback) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        setContentDescription("选色盘，拖动调整色相和饱和度");
        set(initial);
        changed = callback;
    }

    void set(int color) {
        Color.colorToHSV(color,hsv);
        invalidate();
    }

    void brightness(int value) {
        hsv[2] = value / 255f;
        invalidate();
        changed.accept(Color.HSVToColor(hsv));
    }

    int brightness() { return Math.round(hsv[2]*255); }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        cx=w*.5f; cy=h*.5f;
        radius=Math.max(1, Math.min(cx,cy)-11*dp);
        hue = new SweepGradient(cx,cy,new int[]{Color.RED,Color.YELLOW,Color.GREEN,Color.CYAN,
                Color.BLUE,Color.MAGENTA,Color.RED},null);
        saturation = new RadialGradient(cx,cy,radius,Color.WHITE,0x00ffffff, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas c) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        paint.setShader(hue);
        c.drawCircle(cx,cy,radius,paint);
        paint.setShader(saturation);
        c.drawCircle(cx,cy,radius,paint);
        paint.setShader(null);
        // Keep the spectrum legible when starting from a dark system color.
        paint.setColor(Color.HSVToColor(hsv));
        double a = Math.toRadians(hsv[0]);
        float x=cx+radius*hsv[1]*(float)Math.cos(a);
        float y=cy+radius*hsv[1]*(float)Math.sin(a);
        c.drawCircle(x,y,7*dp,paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4*dp);
        paint.setColor(0x88000000);
        c.drawCircle(x,y,7*dp,paint);
        paint.setStrokeWidth(2.3f*dp);
        paint.setColor(Color.WHITE);
        c.drawCircle(x,y,7*dp,paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action=e.getActionMasked();
        float x=e.getX()-cx, y=e.getY()-cy;
        double distance=Math.hypot(x,y);
        if (action==MotionEvent.ACTION_DOWN) {
            if (distance>radius+10*dp) return false;
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL)
            getParent().requestDisallowInterceptTouchEvent(false);
        if (action==MotionEvent.ACTION_CANCEL) return true;
        if (action==MotionEvent.ACTION_UP) performClick();
        hsv[0]=(float)((Math.toDegrees(Math.atan2(y,x))+360)%360);
        hsv[1]=Math.min(1,(float)distance/radius);
        if (hsv[2]==0) hsv[2]=1;
        invalidate();
        changed.accept(Color.HSVToColor(hsv));
        return true;
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }
}
