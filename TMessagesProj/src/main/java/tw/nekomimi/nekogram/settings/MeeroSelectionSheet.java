package tw.nekomimi.nekogram.settings;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.BottomSheet;
import tw.nekomimi.nekogram.MeeroIosSettings;

/** Presentation only: callers retain the original index-to-value mapping and callbacks. */
public final class MeeroSelectionSheet {
    private MeeroSelectionSheet() {}
    private static int dp(float n) { return AndroidUtilities.dp(n); }
    public interface Selection { void choose(int index); }
    public static void show(Context context, String title, String[] options, int selected, Selection callback) {
        if (context == null || options == null) return;
        BottomSheet sheet = new BottomSheet(context, false);
        sheet.setIosPresentationStyle(true);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(20));
        TextView heading = new TextView(context);
        heading.setText(title); heading.setTextSize(20); heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setTextColor(MeeroIosSettings.ink()); heading.setGravity(Gravity.CENTER);
        root.addView(heading, new LinearLayout.LayoutParams(-1, dp(48)));
        EditText search = new EditText(context);
        search.setSingleLine(true); search.setTextSize(16); search.setHint("بحث");
        search.setContentDescription("بحث في الاختيارات");
        search.setTextColor(MeeroIosSettings.ink()); search.setHintTextColor(MeeroIosSettings.secondary());
        search.setPadding(dp(14), 0, dp(14), 0);
        GradientDrawable field = new GradientDrawable(); field.setColor(MeeroIosSettings.background()); field.setCornerRadius(dp(12));
        search.setBackground(field);
        root.addView(search, new LinearLayout.LayoutParams(-1, dp(44)));
        ScrollView scroll = new ScrollView(context); scroll.setFillViewport(false);
        LinearLayout rows = new LinearLayout(context); rows.setOrientation(LinearLayout.VERTICAL);
        TextView[] cells = new TextView[options.length];
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            TextView row = new TextView(context); cells[i] = row;
            row.setText((i == selected ? "✓  " : "     ") + options[i]);
            row.setTextSize(17); row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            row.setPadding(dp(16), dp(14), dp(16), dp(14)); row.setMinHeight(dp(52));
            row.setTextColor(i == selected ? MeeroIosSettings.accent() : MeeroIosSettings.ink());
            row.setSelected(i == selected);
            row.setContentDescription(options[i] + (i == selected ? "، محدد" : ""));
            if (i == selected) { GradientDrawable bg = new GradientDrawable(); bg.setColor(0x18007AFF); bg.setCornerRadius(dp(12)); row.setBackground(bg); }
            row.setOnClickListener(v -> { sheet.dismiss(); callback.choose(index); });
            rows.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        scroll.addView(rows);
        int height = Math.min(dp(360), Math.max(dp(60), AndroidUtilities.displaySize.y / 2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, height));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString().toLowerCase(java.util.Locale.ROOT).trim();
                for (int i = 0; i < cells.length; i++) cells[i].setVisibility(options[i].toLowerCase(java.util.Locale.ROOT).contains(query) ? View.VISIBLE : View.GONE);
            }
            public void afterTextChanged(Editable e) {}
        });
        sheet.setCustomView(root); sheet.setBackgroundColor(MeeroIosSettings.surface()); sheet.show();
    }
}
