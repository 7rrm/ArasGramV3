package org.telegram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.utils.glass.GlassAppearanceConfig;
import org.telegram.utils.glass.GlassEngine;
import org.telegram.utils.glass.IosPanelMaterial;
import org.telegram.utils.glass.source.GlassSourceRenderNode;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Live controls for appearance, independent from power-saver enablement flags. */
public class GlassAppearanceActivity extends BaseFragment {
    private Preview preview;
    private SeekBar blur, tint;
    private TextView blurLabel, tintLabel;

    private String text(int id) { return LocaleController.getString(id); }
    private TextView label(Context context, String value, int size) {
        TextView v = new TextView(context);
        v.setText(value); v.setTextSize(size);
        v.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        v.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        return v;
    }

    @Override public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(text(R.string.MeeroGlassAppearance));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(16), dp(20), dp(28));
        scroll.addView(column);
        column.addView(label(context, text(R.string.MeeroGlassLivePreview), 18));
        preview = new Preview(context);
        preview.setContentDescription(text(R.string.MeeroGlassLivePreview));
        column.addView(preview, new LinearLayout.LayoutParams(-1, dp(248)));
        TextView note = label(context, text(R.string.MeeroGlassPreviewNote), 13);
        note.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        column.addView(note);
        blurLabel = label(context, "", 16);
        blurLabel.setPadding(0, dp(24), 0, dp(4)); column.addView(blurLabel);
        blur = slider(context, text(R.string.MeeroGlassBlurStrength)); column.addView(blur, new LinearLayout.LayoutParams(-1, dp(48)));
        tintLabel = label(context, "", 16);
        tintLabel.setPadding(0, dp(20), 0, dp(4)); column.addView(tintLabel);
        tint = slider(context, text(R.string.MeeroGlassTintStrength)); column.addView(tint, new LinearLayout.LayoutParams(-1, dp(48)));
        TextView hint = label(context, text(R.string.MeeroGlassTuningHint), 14);
        hint.setPadding(0, dp(16), 0, dp(16)); column.addView(hint);
        TextView reset = label(context, text(R.string.MeeroGlassReset), 16);
        reset.setGravity(Gravity.CENTER); reset.setPadding(dp(12), dp(14), dp(12), dp(14));
        reset.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
        reset.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        reset.setOnClickListener(v -> {
            GlassAppearanceConfig.set(50, 50, true);
            blur.setProgress(50); tint.setProgress(50); update();
        });
        column.addView(reset, new LinearLayout.LayoutParams(-1, -2));
        blur.setProgress(GlassAppearanceConfig.getBlur()); tint.setProgress(GlassAppearanceConfig.getTint());
        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (!fromUser) return;
                GlassAppearanceConfig.set(blur.getProgress(), tint.getProgress(), false); update();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) { GlassAppearanceConfig.save(); }
        };
        blur.setOnSeekBarChangeListener(listener); tint.setOnSeekBarChangeListener(listener);
        update(); fragmentView = scroll; return fragmentView;
    }
    private SeekBar slider(Context context, String title) {
        SeekBar v = new SeekBar(context); v.setMax(100); v.setContentDescription(title);
        if (Build.VERSION.SDK_INT >= 21) {
            android.content.res.ColorStateList c = android.content.res.ColorStateList.valueOf(getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
            v.setProgressTintList(c); v.setThumbTintList(c);
        }
        return v;
    }
    private void update() {
        blurLabel.setText(text(R.string.MeeroGlassBlurStrength) + "  " + LocaleController.formatNumber(GlassAppearanceConfig.getBlur(), ',') + "%");
        tintLabel.setText(text(R.string.MeeroGlassTintStrength) + "  " + LocaleController.formatNumber(GlassAppearanceConfig.getTint(), ',') + "%");
        if (preview != null) preview.invalidate();
    }
    @Override public void onPause() { GlassAppearanceConfig.save(); super.onPause(); }
    @Override public void onFragmentDestroy() { GlassAppearanceConfig.save(); super.onFragmentDestroy(); }

    private class Preview extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        // API-specific objects are created only on API 31+, never in field initializers.
        private GlassSourceRenderNode source;
        private BlurredBackgroundDrawable glass;
        Preview(Context c) { super(c); setLayerType(View.LAYER_TYPE_HARDWARE, null); }
        private void background(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            canvas.drawColor(Theme.isCurrentThemeDark() ? 0xff141a24 : 0xffd6e5ed);
            paint.setColor(0xff328baa); canvas.drawCircle(w * .18f, h * .35f, dp(84), paint);
            paint.setColor(0xffa875b9); canvas.drawCircle(w * .87f, h * .7f, dp(92), paint);
            paint.setColor(0xffe4be78); canvas.drawRect(w * .45f, 0, w * .63f, h, paint);
            paint.setColor(Theme.isCurrentThemeDark() ? 0xff0b1019 : 0xffedf3fa);
            canvas.drawRoundRect(dp(18), dp(76), w - dp(18), dp(174), dp(18), dp(18), paint);
            paint.setColor(Theme.isCurrentThemeDark() ? 0xffa4b0c0 : 0xff344c60);
            paint.setTextSize(dp(14)); paint.setTextAlign(Paint.Align.CENTER);
            for (int y = 100; y < 174; y += 28) canvas.drawText(text(R.string.MeeroGlassPreviewMessage), w / 2f, dp(y), paint);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas); background(canvas);
            boolean dark = Theme.isCurrentThemeDark();
            if (Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated()) {
                if (source == null) {
                    source = new GlassSourceRenderNode(null);
                    glass = new BlurredBackgroundDrawable(source);

                    glass.setLiquidGlassEffectAllowed();
                    glass.setColorProvider(BlurredBackgroundProviderImpl.topPanelChatActivity(getResourceProvider()));
                    glass.setPadding(dp(6)); glass.setRadius(dp(24));
                }
                android.graphics.RecordingCanvas recording = source.beginRecording(getWidth(), getHeight());
                background(recording); source.endRecording();
                org.telegram.utils.glass.GlassSettings settings = GlassEngine.getCurrentGlassSettings();
                float radius = settings.isBlurEnabled ? dp(settings.isLiquidGlassEnabled ? 2 : 36) : 0;
                if (settings.isBlurEnabled && settings.isLiquidGlassEnabled && Build.VERSION.SDK_INT >= 33) {
                    source.setBlur(radius, RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(new ColorMatrix(IosPanelMaterial.androidColorMatrix()))));
                } else source.setBlur(radius);
                glass.setGlassSettings(settings); glass.updateColors();
                glass.setBounds(dp(10), dp(24), getWidth() - dp(10), dp(82)); glass.draw(canvas);
                glass.setBounds(dp(10), dp(182), getWidth() - dp(10), dp(240)); glass.draw(canvas);
            } else {
                // Older devices keep their supported fallback, not a simulated screenshot of GPU glass.
                paint.setColor(GlassAppearanceConfig.tintColor(IosPanelMaterial.fillColor(dark)));
                canvas.drawRoundRect(dp(16), dp(30), getWidth() - dp(16), dp(76), dp(24), dp(24), paint);
                canvas.drawRoundRect(dp(16), dp(188), getWidth() - dp(16), dp(234), dp(24), dp(24), paint);
            }
            paint.setColor(dark ? Color.WHITE : 0xff15212c); paint.setTextSize(dp(17)); paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(text(R.string.MeeroGlassAppearance), getWidth()/2f, dp(60), paint);
            canvas.drawText(text(R.string.TypeMessage), getWidth()/2f, dp(218), paint);
        }
        @Override protected boolean verifyDrawable(android.graphics.drawable.Drawable who) { return who == glass || super.verifyDrawable(who); }
    }
}
