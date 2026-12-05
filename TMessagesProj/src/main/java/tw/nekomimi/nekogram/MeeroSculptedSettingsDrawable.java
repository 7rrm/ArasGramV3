package tw.nekomimi.nekogram;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Static, resolution-aware sculpted wallpaper. Cached once per size, never animated. */
public final class MeeroSculptedSettingsDrawable extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private Bitmap image;
    private int opacity = 255;

    @Override protected void onBoundsChange(Rect bounds) {
        image = null;
    }

    private void render(int w, int h) {
        // A bounded wallpaper cache avoids full-screen offscreen work on every list frame.
        int bw = Math.min(w, 900), bh = Math.max(1, Math.round(h * (bw / (float) w)));
        image = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(image);
        c.scale(bw / 1080f, bh / 2200f);
        c.drawColor(0xFF07080D);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < 8; i++) {
            float y = 170 + i * 285;
            Path ribbon = new Path();
            ribbon.moveTo(-180, y + 125);
            ribbon.cubicTo(170, y + 330, 580, y - 300, 1260, y + 100);
            ribbon.lineTo(1260, y + 370);
            ribbon.cubicTo(620, y - 20, 160, y + 640, -180, y + 390);
            ribbon.close();
            boolean rose = i % 3 == 1;
            p.setShader(new LinearGradient(0, y - 70, 240, y + 430,
                    rose ? new int[]{0xFF180A15, 0xFF76203F, 0xFF340C22, 0xFF09080F}
                         : new int[]{0xFF0A0D15, 0xFF344054, 0xFF161C29, 0xFF05060A},
                    new float[]{0f, .3f, .5f, 1f}, Shader.TileMode.CLAMP));
            p.setStyle(Paint.Style.FILL);
            c.drawPath(ribbon, p);
            Path rim = new Path();
            rim.moveTo(-180, y + 125);
            rim.cubicTo(170, y + 330, 580, y - 300, 1260, y + 100);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(rose ? 0x686F3454 : 0x503C4F6C);
            c.drawPath(rim, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(540, 900, 1400,
                new int[]{0x08000000, 0xA6000000}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 1080, 2200, p);
    }

    @Override public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        if (image == null) render(b.width(), b.height());
        paint.setAlpha(opacity);
        canvas.drawBitmap(image, null, b, paint);
    }
    @Override public void setAlpha(int alpha) { opacity = alpha; invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
