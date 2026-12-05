package tw.nekomimi.nekogram;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;

/** A joined row surface: only the outermost rows paint the four card corners. */
final class MeeroCornerGlassDrawable extends Drawable {
    private final boolean top, bottom, divider;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path surface = new Path(), accents = new Path();
    private final RectF box = new RectF();
    private int opacity = 255;
    MeeroCornerGlassDrawable(boolean top, boolean bottom, boolean divider) {
        this.top = top; this.bottom = bottom; this.divider = divider;
    }
    @Override public void draw(Canvas c) {
        box.set(getBounds());
        float inset = AndroidUtilities.dpf2(.65f);
        box.inset(inset, inset);
        float r = Math.min(AndroidUtilities.dp(22), Math.min(box.width(), box.height()) / 2f);
        float rt = top ? r : 0, rb = bottom ? r : 0;
        surface.reset();
        surface.addRoundRect(box, new float[]{rt,rt,rt,rt,rb,rb,rb,rb}, Path.Direction.CW);
        paint.setShader(null); paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x24131721); paint.setAlpha(36 * opacity / 255);
        c.drawPath(surface, paint);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(AndroidUtilities.dpf2(.6f));
        paint.setColor(0x20FFFFFF); paint.setAlpha(32 * opacity / 255);
        c.drawPath(surface, paint);
        accents.reset();
        float x=box.left, y=box.top, right=box.right, b=box.bottom;
        float arm=Math.min(AndroidUtilities.dp(26), box.width()/6f);
        float leg=Math.min(AndroidUtilities.dp(10), Math.max(0, box.height()/2f-r));
        if(top) {
            accents.moveTo(x,y+r+leg); accents.lineTo(x,y+r);
            accents.quadTo(x,y,x+r,y); accents.lineTo(x+r+arm,y);
            accents.moveTo(right-r-arm,y); accents.lineTo(right-r,y);
            accents.quadTo(right,y,right,y+r); accents.lineTo(right,y+r+leg);
        }
        if(bottom) {
            accents.moveTo(x,b-r-leg); accents.lineTo(x,b-r);
            accents.quadTo(x,b,x+r,b); accents.lineTo(x+r+arm,b);
            accents.moveTo(right-r-arm,b); accents.lineTo(right-r,b);
            accents.quadTo(right,b,right,b-r); accents.lineTo(right,b-r-leg);
        }
        paint.setShader(new LinearGradient(box.left, 0, box.right, 0,
                new int[]{0xFFE079B0,0xFF9679F0}, null, Shader.TileMode.CLAMP));
        paint.setAlpha(200 * opacity / 255);
        paint.setStrokeWidth(AndroidUtilities.dpf2(1.1f)); paint.setStrokeCap(Paint.Cap.ROUND);
        c.drawPath(accents,paint);
        paint.setShader(null);
        if(divider) {
            paint.setColor(0x19FFFFFF); paint.setAlpha(25 * opacity / 255);
            paint.setStrokeWidth(AndroidUtilities.dpf2(.5f));
            c.drawLine(x+(LocaleController.isRTL?0:AndroidUtilities.dp(16)),y,
                    right-(LocaleController.isRTL?AndroidUtilities.dp(16):0),y,paint);
        }
    }
    @Override public void setAlpha(int a) {opacity=a;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f) {paint.setColorFilter(f);invalidateSelf();}
    @Override public int getOpacity() {return PixelFormat.TRANSLUCENT;}
}
