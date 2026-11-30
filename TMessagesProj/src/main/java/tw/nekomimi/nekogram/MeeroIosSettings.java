package tw.nekomimi.nekogram;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;

import tw.nekomimi.nekogram.config.CellGroup;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import tw.nekomimi.nekogram.ui.cells.HeaderCell;

/** Inset-grouped settings skin. Never writes configuration or handles row input. */
public final class MeeroIosSettings {
    private MeeroIosSettings() {}

    public static boolean enabled() { return !MeeroGlassTheme.enabled(); }
    private static boolean dark() { return MeeroGlassTheme.isNight(); }
    public static int background() { return dark() ? 0xFF000000 : 0xFFF2F2F7; }
    public static int surface() { return dark() ? 0xFF1C1C1E : Color.WHITE; }
    public static int ink() { return dark() ? Color.WHITE : 0xFF1C1C1E; }
    public static int secondary() { return dark() ? 0xFF98989F : 0xFF6C6C70; }
    public static int accent() { return dark() ? 0xFF0A84FF : 0xFF007AFF; }
    private static int divider() { return dark() ? 0xFF38383A : 0xFFD9D9DE; }
    private static int dp(float value) { return AndroidUtilities.dp(value); }

    /** Live provider: an existing page immediately returns to its glass provider on toggle. */
    public static Theme.ResourcesProvider wrap(final Theme.ResourcesProvider base) {
        return key -> {
            if (enabled()) {
                if (key == Theme.key_windowBackgroundGray || key == Theme.key_actionBarDefault
                        || key == Theme.key_avatar_backgroundActionBarBlue) return background();
                if (key == Theme.key_windowBackgroundWhite || key == Theme.key_dialogBackground) return surface();
                if (key == Theme.key_windowBackgroundGrayShadow) return Color.TRANSPARENT;
                if (key == Theme.key_windowBackgroundWhiteBlackText || key == Theme.key_actionBarDefaultTitle
                        || key == Theme.key_actionBarDefaultIcon || key == Theme.key_avatar_actionBarIconBlue
                        || key == Theme.key_dialogTextBlack) return ink();
                if (key == Theme.key_windowBackgroundWhiteGrayText2
                        || key == Theme.key_windowBackgroundWhiteBlueHeader) return secondary();
                if (key == Theme.key_windowBackgroundWhiteValueText || key == Theme.key_windowBackgroundWhiteBlueText || key == Theme.key_dialogTextBlue) return accent();
                if (key == Theme.key_divider) return divider();
                if (key == Theme.key_listSelector || key == Theme.key_actionBarDefaultSelector
                        || key == Theme.key_settings_listSelector) return dark() ? 0x28FFFFFF : 0x16000000;
            }
            return base != null ? base.getColor(key) : Theme.getColor(key);
        };
    }

    public static void applyChrome(View fragment, RecyclerListView list, ActionBar bar, boolean cellGroup) {
        if (!enabled() || fragment == null || list == null) return;
        fragment.setBackgroundColor(background());
        // Keep RecyclerListView's section geometry/hit-testing, but never paint
        // a second full-width card beneath the actual inset group backgrounds.
        list.setSections(cellGroup ? MeeroGlassSupport::cellGroupSectionsKeep : MeeroGlassSupport::legacySectionsKeep,
                dp(16), dp(6), (canvas, rect, rx, ry, alpha) -> {}, true);
        list.setSelectorDrawableColor(dark() ? 0x28FFFFFF : 0x16000000);
        list.setVerticalScrollBarEnabled(false);
        list.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        if (bar != null) {
            bar.setBackgroundColor(background());
            bar.setTitleColor(ink());
            bar.setItemsColor(accent(), false);
        }
    }

    public static void legacy(RecyclerView.ViewHolder holder, int position, RecyclerView.Adapter adapter) {
        int type = holder.getItemViewType();
        int edge = MeeroGlassSupport.isLegacyCardType(type)
                ? MeeroGlassSupport.legacyCardPos(adapter, position) : 0;
        style(holder.itemView, edge, type == BaseNekoSettingsActivity.TYPE_HEADER, position);
    }

    private static final java.util.WeakHashMap<View, Boolean> choices = new java.util.WeakHashMap<>();
    public static boolean isChoice(View view) { return Boolean.TRUE.equals(choices.get(view)); }
    public static void classifyChoice(View view, int position, CellGroup group) {
        boolean choice = false;
        if (group != null && position >= 0 && position < group.rows.size()) {
            Object row = group.rows.get(position);
            choice = row instanceof tw.nekomimi.nekogram.config.cell.ConfigCellSelectBox
                    && ((tw.nekomimi.nekogram.config.cell.ConfigCellSelectBox) row).isListChoice();
            if (row instanceof tw.nekomimi.nekogram.config.cell.ConfigCellCustom
                    && row instanceof tw.nekomimi.nekogram.config.cell.WithKey) {
                String key = ((tw.nekomimi.nekogram.config.cell.WithKey) row).getKey();
                choice = "translationProvider".equals(key) || "TranslateTo".equals(key)
                        || "ArticleTranslationProvider".equals(key) || "LlmModelName".equals(key);
            }
        }
        choices.put(view, choice);
    }

    public static void cells(RecyclerView.ViewHolder holder, int position, CellGroup group) {
        View view = holder.itemView;
        classifyChoice(view, position, group);
        int edge = MeeroGlassSupport.cellGroupCardPos(group, position);
        // Sections without an explicit header still form one group. The
        // existing glass classifier intentionally excludes them; we must not.
        if (edge == 0 && MeeroGlassSupport.cellGroupSectionsKeep(view) && !(view instanceof HeaderCell)) {
            boolean first = position == 0 || !isContent(group, position - 1);
            boolean last = position == group.rows.size() - 1 || !isContent(group, position + 1);
            edge = first ? (last ? 1 : 2) : (last ? 4 : 3);
        }
        style(view, edge, view instanceof HeaderCell, position);
        if (enabled() && view instanceof org.telegram.ui.Cells.TextSettingsCell
                && position >= 0 && position < group.rows.size()
                && isChoice(view)) {
            ((org.telegram.ui.Cells.TextSettingsCell) view).setTextValueColor(0xFFD8EAFF);
        }

    }

    private static boolean isContent(CellGroup group, int index) {
        if (index < 0 || index >= group.rows.size()) return false;
        Object row = group.rows.get(index);
        return !(row instanceof tw.nekomimi.nekogram.config.cell.ConfigCellHeader)
                && !(row instanceof tw.nekomimi.nekogram.config.cell.ConfigCellDivider);
    }

    private static void style(View view, int edge, boolean header, int position) {
        if (!enabled() || view == null) return;
        if (view.getLayoutParams() instanceof RecyclerView.LayoutParams) {
            RecyclerView.LayoutParams params = (RecyclerView.LayoutParams) view.getLayoutParams();
            // The section decoration already supplies the 16dp inset.
            int margin = 0;
            if (params.leftMargin != margin || params.rightMargin != margin || params.topMargin != 0 || params.bottomMargin != 0) {
                params.setMargins(margin, 0, margin, 0);
                view.setLayoutParams(params);
            }
        }
        if ("meeroIosSettingsHero".equals(view.getTag())) return;
        styleSwitches(view);
        MeeroGlassSupport.attachPressPulse(view, false);
        view.setTranslationY(0f);
        // No entrance stagger on rebinding: scrolling is a continuous list.
        view.setBackground(edge == 0 ? null : new GroupBackground(edge));
        if (view instanceof HeaderCell) {
            MeeroGlassSupport.styleHeaderCell(view, false);
            ((HeaderCell) view).setTextColor(secondary());
            TextView title = ((HeaderCell) view).getTextView();
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            title.setLetterSpacing(0f);
        }
        View rule = view.findViewWithTag(MeeroGlassSupport.GLASS_RULE);
        if (rule != null) rule.setVisibility(View.GONE);
        ArrayList<TextView> texts = new ArrayList<>();
        MeeroGlassSupport.collectTextViews(view, texts);
        for (int i = 0; i < texts.size(); i++) {
            TextView text = texts.get(i);
            if ("meeroIosCategorySubtitle".equals(text.getTag())) { text.setTextColor(secondary()); continue; }
            int previous = text.getCurrentTextColor();
            boolean destructive = Color.red(previous) > Color.green(previous) * 1.5f
                    && Color.red(previous) > Color.blue(previous) * 1.3f;
            if (!destructive) text.setTextColor(header || edge == 0 || i > 0 ? secondary() : ink());
            // Do not touch EditText, spans, input configuration or custom previews.
            if (edge != 0 && i == 0 && !(text instanceof android.widget.EditText)) {
                text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            }
        }
        AnimatedTextView value = MeeroGlassSupport.findAnimatedText(view);
        if (value != null) {
            boolean choice = isChoice(view) && view instanceof org.telegram.ui.Cells.TextSettingsCell
                    && value.getVisibility() == View.VISIBLE && value.getText() != null && value.getText().length() > 0;
            value.setBackground(choice ? new ChoiceBackground() : null);
            value.setPadding(choice ? dp(LocaleController.isRTL ? 26 : 10) : 0, 0,
                    choice ? dp(LocaleController.isRTL ? 10 : 26) : 0, 0);
            value.setTextColor(choice ? 0xFFD8EAFF : secondary());
            value.setTextSize(dp(13));
        }
        if (view instanceof TextCell) {
            ((TextCell) view).setMeeroIconTile(position);
            ((TextCell) view).setMeeroDividerEnabled(false);
        }
    }

    private static void styleSwitches(View view) {
        if (view instanceof org.telegram.ui.Components.Switch) {
            ((org.telegram.ui.Components.Switch) view).setIosSettingsStyle(false);
        } else if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup parent = (android.view.ViewGroup) view;
            for (int i = 0; i < parent.getChildCount(); i++) styleSwitches(parent.getChildAt(i));
        }
    }

    /** Small value chip and separate up/down indicator; bounds stay within the measured value view. */
    public static Drawable choiceBackground(boolean glass) { return new ChoiceBackground(glass); }
    private static final class ChoiceBackground extends Drawable {
        private final boolean glass;
        ChoiceBackground() { this(false); }
        ChoiceBackground(boolean glass) { this.glass = glass; }
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path arrows = new Path();
        @Override public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            boolean rtl = LocaleController.isRTL;
            float cy = b.exactCenterY();
            rect.set(b.left + (rtl ? dp(19) : 0), cy - dp(14), b.right - (rtl ? 0 : dp(19)), cy + dp(14));
            paint.setColor(glass ? (MeeroGlassTheme.isNight() ? 0xFF40263A : 0xFFFFE1ED) : 0xFF174A80); canvas.drawRoundRect(rect, dp(8), dp(8), paint);
            float x = rtl ? b.left + dp(8) : b.right - dp(8);
            paint.setColor(glass ? MeeroGlassTheme.ACC1 : accent());
            arrows.reset();
            arrows.moveTo(x, cy - dp(7)); arrows.lineTo(x - dp(3.5f), cy - dp(2)); arrows.lineTo(x + dp(3.5f), cy - dp(2)); arrows.close();
            arrows.moveTo(x, cy + dp(7)); arrows.lineTo(x - dp(3.5f), cy + dp(2)); arrows.lineTo(x + dp(3.5f), cy + dp(2)); arrows.close();
            canvas.drawPath(arrows, paint);
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Adjacent rows share the same fill; only group ends are rounded. No row outlines. */
    private static final class GroupBackground extends Drawable {
        private final int edge;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        GroupBackground(int edge) { this.edge = edge; }
        @Override public void draw(Canvas canvas) {
            float top = edge == 1 || edge == 2 ? dp(14) : 0;
            float bottom = edge == 1 || edge == 4 ? dp(14) : 0;
            rect.set(getBounds());
            path.reset();
            path.addRoundRect(rect, new float[]{top, top, top, top, bottom, bottom, bottom, bottom}, Path.Direction.CW);
            paint.setColor(surface());
            canvas.drawPath(path, paint);
            if (edge == 3 || edge == 4) {
                paint.setColor(divider());
                float inset = dp(16);
                canvas.drawRect(LocaleController.isRTL ? rect.left : rect.left + inset,
                        rect.top, LocaleController.isRTL ? rect.right - inset : rect.right,
                        rect.top + 1, paint);
            }
        }
        @Override public void setAlpha(int alpha) { /* themed solid group */ }
        @Override public void setColorFilter(ColorFilter filter) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
