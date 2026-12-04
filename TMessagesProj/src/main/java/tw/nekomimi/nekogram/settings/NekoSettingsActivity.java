package tw.nekomimi.nekogram.settings;

import tw.nekomimi.nekogram.MeeroStrings;

import static android.view.View.OVER_SCROLL_NEVER;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.net.Uri;
import android.os.Build;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.BasePermissionsActivity;
import org.telegram.ui.Cells.SettingsSearchCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.DocumentSelectActivity;
import org.telegram.ui.LaunchActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.UUID;

import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.helpers.AppRestartHelper;
import tw.nekomimi.nekogram.helpers.CloudSettingsHelper;
import tw.nekomimi.nekogram.helpers.PasscodeHelper;
import tw.nekomimi.nekogram.helpers.SettingsBackupHelper;
import tw.nekomimi.nekogram.helpers.SettingsHelper;
import tw.nekomimi.nekogram.helpers.SettingsSearchResult;
import tw.nekomimi.nekogram.utils.AlertUtil;

public class NekoSettingsActivity extends BaseNekoSettingsActivity {

    private final int organizedCategory;
    private final int[] organizedRows = new int[7];
    static final int[] CATEGORY_SUBTITLES = {R.string.MeeroCategorySummary0, R.string.MeeroCategorySummary1, R.string.MeeroCategorySummary2, R.string.MeeroCategorySummary3, R.string.MeeroCategorySummary4, R.string.MeeroCategorySummary5, R.string.MeeroCategorySummary6};
    static final int[] CATEGORY_TITLES = {R.string.MeeroCategory0, R.string.MeeroCategory1, R.string.MeeroCategory2, R.string.MeeroCategory3, R.string.MeeroCategory4, R.string.MeeroCategory5, R.string.MeeroCategory6};
    public NekoSettingsActivity() { this(0); }
    public NekoSettingsActivity(int category) { organizedCategory = category; java.util.Arrays.fill(organizedRows, -1); }

    private static final int TYPE_IOS_HERO = 101;
    private static final int TYPE_IOS_FOOTER = 102;
    private int iosHeroRow = -1, iosGapOne = -1, iosGapTwo = -1, iosGapThree = -1, iosFooterRow = -1;
    private boolean iosRowsMode;
    private boolean lastGlassMode;
    private int organizedDataHeader = -1, organizedAboutHeader = -1, organizedAboutGap = -1;
    private ActionBarMenu iosHeaderMenu;

    private static final int MENU_SEARCH = 1;
    private static final int MENU_SYNC = 2;

    /**
     * MeeroX: section titles. This screen had none - every entry was a plain
     * row - so the grouped-card styling had nothing to title. These give each
     * card a heading the way the reference settings layout does.
     */
    private int meeroHeaderCategories;
    private int meeroHeaderData;
    private int meeroHeaderInfo;

    /**
     * MeeroX: entry for the combined MeeroX screen.
     *
     * Sits first in the categories card because it is the fork's own section -
     * the rows under it are all stock Nekogram ones.
     */
    private int meeroRow;
    private int newsTabRow = -1;
    /** MeeroX v98: Auto-reply entry directly below the MeeroX section row. */
    private int autoReplyRow;
    private int autoPostRow;
    private int userBotRow;
    /** MeeroX v102: activity details + account watching entries (v102 requests). */
    private int activityStatsRow;
    private int watchRow;
    /** MeeroX v103: delete/edit catcher entry. */
    private int hunterRow;
    /** MeeroX v105: keyword alert + view-once guard entries. */
    private int keywordRow;
    /** MeeroX v161: theme mixer entry (his approved pick). v232: the smart
     * folders entry went away on his order («احذف ميزة المجلدات الذكية»)
     * after the page exited the app on press. */
    private int mixerRow;
    private int onceGuardRow;
    /** MeeroX v106: chat lock entry. */
    private int lockRow;

    private int generalRow;
    private int translatorRow;
    private int chatRow;
    private int passcodeRow;
    private int experimentRow;
    private int fontsRow;
    private int categoriesEndRow;

    private int importSettingsRow;
    private int exportSettingsRow;
    private int resetSettingsRow;
    private int appRestartRow;
    private int nSettingsEndRow;


    private int aboutRow;

    /** MeeroX: section titles follow the grouped-card style switch. */
    private static boolean meeroHeadersEnabled() {
        try {
            return tw.nekomimi.nekogram.NekoConfig.meeroCards.Bool();
        } catch (Throwable e) {
            return false;
        }
    }

    @Override
    protected void updateRows() {
        super.updateRows();
        iosRowsMode = tw.nekomimi.nekogram.MeeroGlassTheme.enabled();
        lastGlassMode = tw.nekomimi.nekogram.MeeroGlassTheme.enabled();
        organizedDataHeader = organizedAboutHeader = organizedAboutGap = -1;
        newsTabRow = -1;
        iosHeroRow = iosGapOne = iosGapTwo = iosGapThree = iosFooterRow = -1;
        if (iosRowsMode) {
            // Root is now category navigation. Subpages retain the original feature callbacks.
            meeroRow = autoReplyRow = autoPostRow = userBotRow = activityStatsRow = watchRow = hunterRow = keywordRow = mixerRow = onceGuardRow = lockRow = generalRow = translatorRow = chatRow = passcodeRow = experimentRow = fontsRow = categoriesEndRow = importSettingsRow = exportSettingsRow = resetSettingsRow = appRestartRow = nSettingsEndRow = aboutRow = -1;
            meeroHeaderCategories = meeroHeaderData = meeroHeaderInfo = -1;
            java.util.Arrays.fill(organizedRows, -1);
            iosHeroRow = organizedCategory == 0 ? addRow() : -1;
            if (organizedCategory == 0) {
                meeroHeaderCategories = addRow();
                organizedRows[0] = addRow(); organizedRows[1] = addRow();
                iosGapOne = addRow(); meeroHeaderData = addRow();
                organizedRows[2] = addRow(); organizedRows[3] = addRow();
                iosGapTwo = addRow(); meeroHeaderInfo = addRow();
                organizedRows[4] = addRow(); organizedRows[5] = addRow(); organizedRows[6] = addRow();
                iosGapThree = addRow();
                organizedDataHeader = addRow();
                exportSettingsRow = addRow(); importSettingsRow = addRow();
                resetSettingsRow = addRow(); appRestartRow = addRow();
                organizedAboutGap = addRow(); organizedAboutHeader = addRow(); aboutRow = addRow();
            } else if (organizedCategory == 1) {
                meeroRow = addRow(); generalRow = addRow(); mixerRow = addRow(); fontsRow = addRow();
                newsTabRow = addRow();
            } else if (organizedCategory == 2) {
                generalRow = addRow(); chatRow = addRow();
            } else if (organizedCategory == 3) {
                generalRow = addRow(); lockRow = addRow();
                passcodeRow = !PasscodeHelper.isSettingsHidden() ? addRow() : -1;
            } else if (organizedCategory == 4) {
                generalRow = addRow(); activityStatsRow = addRow(); watchRow = addRow(); hunterRow = addRow(); keywordRow = addRow();
            } else if (organizedCategory == 5) {
                autoReplyRow = addRow(); autoPostRow = addRow(); userBotRow = addRow(); experimentRow = addRow();
            } else if (organizedCategory == 6) {
                generalRow = addRow(); onceGuardRow = addRow();
            } else if (organizedCategory == 7) {
                translatorRow = addRow();
            }
            categoriesEndRow = addRow(); iosFooterRow = addRow();
            return;
        }

        meeroHeaderCategories = meeroHeadersEnabled() ? addRow() : -1;
        meeroRow = addRow();
        autoReplyRow = addRow();
        autoPostRow = addRow();
        userBotRow = addRow();
        activityStatsRow = addRow();
        watchRow = addRow();
        hunterRow = addRow();
        keywordRow = addRow();
        mixerRow = addRow();
        onceGuardRow = addRow();
        lockRow = addRow();
        generalRow = addRow();
        translatorRow = addRow();
        chatRow = addRow();
        if (!PasscodeHelper.isSettingsHidden()) {
            passcodeRow = addRow();
        } else {
            passcodeRow = -1;
        }
        experimentRow = addRow();
        fontsRow = addRow();
        categoriesEndRow = addRow();

        meeroHeaderData = meeroHeadersEnabled() ? addRow() : -1;
        exportSettingsRow = addRow();
        importSettingsRow = addRow();
        resetSettingsRow = addRow();
        appRestartRow = addRow();
        nSettingsEndRow = addRow();

        meeroHeaderInfo = meeroHeadersEnabled() ? addRow() : -1;
        aboutRow = addRow();
    }

    @Override
    public View createView(Context context) {
        View view = super.createView(context);

        ActionBarMenu menu = actionBar.createMenu();
        iosHeaderMenu = menu;
        if (organizedCategory == 0) menu.addItem(MENU_SEARCH, R.drawable.outline_header_search, resourcesProvider);
        if (organizedCategory == 0) menu.addItem(MENU_SYNC, R.drawable.cloud_sync, resourcesProvider);
        // MeeroX: group the two header buttons under one rounded surface, the
        // way the chats header does. This screen has no liquid-glass factory,
        // so the capsule is a tinted rounded rect rather than real blur.
        if (iosRowsMode) {
            applyCompactTitle();
        } else {
            actionBar.setTitle(getActionBarTitle());
            meeroGroupHeaderButtons(menu);
        }

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_SEARCH) {
                    showSettingsSearchDialog();
                } else if (id == MENU_SYNC) {
                    CloudSettingsHelper.getInstance().showDialog(NekoSettingsActivity.this);
                }
            }
        });

        return view;
    }

    @Override
    public void onResume() {
        if (lastGlassMode != tw.nekomimi.nekogram.MeeroGlassTheme.enabled()) {
            updateRows();
            // View-type numbers are shared with the old skin; discard cached
            // holders on an explicit skin change so rows get the right class.
            if (listView != null && listAdapter != null) {
                listView.setAdapter(null);
                listView.getRecycledViewPool().clear();
                listView.setAdapter(listAdapter);
            }
        }
        super.onResume();
        if (iosRowsMode) {
            applyCompactTitle();
            if (iosHeaderMenu != null) iosHeaderMenu.setBackground(null);
        } else {
            actionBar.doNotDrawCenterGlass = false;
            actionBar.setCenterTitleAndGlass(false);
            actionBar.setTitle(getActionBarTitle());
            if (iosHeaderMenu != null) meeroGroupHeaderButtons(iosHeaderMenu);
        }
    }

    private void applyCompactTitle() {
        actionBar.setTitle(organizedCategory > 0 ? getString(CATEGORY_TITLES[organizedCategory - 1]) : getString(R.string.Settings));
        actionBar.doNotDrawCenterGlass = !tw.nekomimi.nekogram.MeeroGlassTheme.enabled();
        actionBar.setCenterTitleAndGlass(true);
        if (actionBar.getTitleTextView() != null) actionBar.getTitleTextView().setTextSize(18);
    }

    /** A real scrollable large-title/search header, not a screenshot decoration. */
    private View createIosHero(Context context, boolean footer) {
        android.widget.LinearLayout column = new android.widget.LinearLayout(context);
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        column.setPadding(dp(16), dp(footer ? 12 : 4), dp(16), dp(footer ? 20 : 6));
        column.setTag("meeroIosSettingsHero");
        android.widget.TextView title = new android.widget.TextView(context);
        title.setText(footer ? "ArasGram" : organizedCategory > 0 ? getString(CATEGORY_TITLES[organizedCategory - 1]) : getString(R.string.Settings));
        title.setTextColor(footer ? tw.nekomimi.nekogram.MeeroIosSettings.secondary() : tw.nekomimi.nekogram.MeeroIosSettings.ink());
        title.setTextSize(footer ? 12 : 30);
        title.setGravity(footer ? Gravity.CENTER : (org.telegram.messenger.LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT));
        if (!footer) title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        if (footer) column.addView(title, new android.widget.LinearLayout.LayoutParams(-1, -2));
        if (!footer) {
            android.widget.TextView search = new android.widget.TextView(context);
            search.setText(getString(R.string.Search));
            search.setTextSize(14);
            search.setTextColor(tw.nekomimi.nekogram.MeeroIosSettings.secondary());
            search.setGravity(Gravity.CENTER_VERTICAL | (org.telegram.messenger.LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT));
            search.setPadding(dp(14), 0, dp(14), 0);
            android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
            shape.setColor(tw.nekomimi.nekogram.MeeroIosSettings.surface()); shape.setCornerRadius(dp(11));
            search.setBackground(shape);
            android.graphics.drawable.Drawable magnifier = context.getResources().getDrawable(R.drawable.outline_header_search).mutate();
            magnifier.setColorFilter(new PorterDuffColorFilter(tw.nekomimi.nekogram.MeeroIosSettings.secondary(), PorterDuff.Mode.SRC_IN));
            magnifier.setBounds(0, 0, dp(20), dp(20));
            search.setCompoundDrawablePadding(dp(10));
            search.setCompoundDrawables(org.telegram.messenger.LocaleController.isRTL ? null : magnifier, null,
                    org.telegram.messenger.LocaleController.isRTL ? magnifier : null, null);
            search.setContentDescription(getString(R.string.Search));
            search.setOnClickListener(v -> showSettingsSearchDialog());
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-1, dp(36));
            lp.topMargin = dp(4); column.addView(search, lp);
        }
        column.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
        return column;
    }

    private class IosLinkCell extends TextCell {
        private final android.graphics.Paint chevron = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();
        private final android.widget.TextView subtitle;
        IosLinkCell(Context context) {
            super(context, NekoSettingsActivity.this.getResourceProvider());
            subtitle = new android.widget.TextView(context);
            subtitle.setTag("meeroIosCategorySubtitle");
            subtitle.setTextSize(11); subtitle.setSingleLine(true);
            subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            subtitle.setGravity(org.telegram.messenger.LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
            subtitle.setVisibility(View.GONE); addView(subtitle);
        }
        void setCategorySubtitle(String text) {
            subtitle.setText(text); subtitle.setTextColor(tw.nekomimi.nekogram.MeeroIosSettings.secondary());
            subtitle.setVisibility(text == null ? View.GONE : View.VISIBLE);
            getTextView().setTranslationY(text == null ? 0 : -dp(7));
            requestLayout();
        }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (subtitle.getVisibility() == View.VISIBLE) {
                boolean rtl = org.telegram.messenger.LocaleController.isRTL;
                subtitle.layout(dp(rtl ? 40 : 72), dp(32), getWidth() - dp(rtl ? 72 : 40), dp(51));
            }
        }
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            heightDp = iosRowsMode ? (subtitle.getVisibility() == View.VISIBLE ? 58 : 46) : 50;
            super.onMeasure(widthSpec, heightSpec);
            subtitle.measure(View.MeasureSpec.makeMeasureSpec(Math.max(0, getMeasuredWidth() - dp(112)), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dp(23), View.MeasureSpec.EXACTLY));
        }
        @Override protected void dispatchDraw(android.graphics.Canvas canvas) {
            super.dispatchDraw(canvas);
            if (!iosRowsMode || (getValueTextView().getVisibility() == View.VISIBLE && getValueTextView().getText() != null && getValueTextView().getText().length() > 0)) return;
            boolean rtl = org.telegram.messenger.LocaleController.isRTL;
            float x = rtl ? dp(18) : getWidth() - dp(18), y = getHeight() / 2f;
            float direction = rtl ? -1 : 1;
            path.reset(); path.moveTo(x - direction * dp(3), y - dp(5));
            path.lineTo(x + direction * dp(2), y); path.lineTo(x - direction * dp(3), y + dp(5));
            chevron.setColor(tw.nekomimi.nekogram.MeeroIosSettings.secondary());
            chevron.setStyle(android.graphics.Paint.Style.STROKE); chevron.setStrokeWidth(dp(1.5f));
            chevron.setStrokeCap(android.graphics.Paint.Cap.ROUND); chevron.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            canvas.drawPath(path, chevron);
        }
    }

    /**
     * @noinspection SizeReplaceableByIsEmpty
     */
    private void showSettingsSearchDialog() {
        try {
            Activity parent = getParentActivity();
            if (parent == null) return;

            ArrayList<SettingsSearchResult> results = SettingsHelper.onCreateSearchArray(fragment -> AndroidUtilities.runOnUIThread(() -> {
                try {
                    presentFragment(fragment);
                } catch (Exception ignore) {
                }
            }));

            final ArrayList<SettingsSearchResult> filtered = new ArrayList<>(results);
            final String[] currentQuery = new String[]{""};
            final int searchHeight = dp(36);
            final int clearSize = dp(36);
            final int pad = dp(12);

            LinearLayout containerLayout = new LinearLayout(parent);
            containerLayout.setOrientation(LinearLayout.VERTICAL);
            containerLayout.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

            FrameLayout searchFrame = new FrameLayout(parent);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, searchHeight + dp(12));
            layoutParams.leftMargin = dp(10);
            layoutParams.rightMargin = dp(10);
            layoutParams.topMargin = dp(6);
            layoutParams.bottomMargin = dp(2);
            searchFrame.setLayoutParams(layoutParams);
            searchFrame.setClipToPadding(true);
            searchFrame.setClipChildren(true);

            ImageView searchIcon = new ImageView(parent);
            searchIcon.setScaleType(ImageView.ScaleType.CENTER);
            searchIcon.setImageResource(R.drawable.ic_ab_search_solar);
            searchIcon.setColorFilter(new PorterDuffColorFilter(getThemedColor(Theme.key_windowBackgroundWhiteGrayIcon), PorterDuff.Mode.MULTIPLY));
            searchFrame.addView(searchIcon, LayoutHelper.createFrame(48, 48, Gravity.LEFT | Gravity.CENTER_VERTICAL));

            EditTextBoldCursor searchField = new EditTextBoldCursor(parent);
            searchField.setHint(getString(R.string.Search));
            searchField.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
            searchField.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
            searchField.setSingleLine(true);
            searchField.setBackground(null);
            searchField.setInputType(InputType.TYPE_CLASS_TEXT);
            searchField.setLineColors(getThemedColor(Theme.key_windowBackgroundWhiteInputField), getThemedColor(Theme.key_windowBackgroundWhiteInputFieldActivated), getThemedColor(Theme.key_text_RedRegular));
            searchField.setPadding(dp(61), pad / 2, dp(48), pad / 2);
            searchField.setLayoutParams(new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER_VERTICAL));
            searchFrame.addView(searchField);

            ImageView clearButton = new ImageView(parent);
            clearButton.setScaleType(ImageView.ScaleType.CENTER);
            clearButton.setImageResource(R.drawable.ic_close_white);
            clearButton.setBackground(Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP));
            clearButton.setColorFilter(new PorterDuffColorFilter(getThemedColor(Theme.key_windowBackgroundWhiteGrayIcon), PorterDuff.Mode.MULTIPLY));
            clearButton.setLayoutParams(new FrameLayout.LayoutParams(clearSize, clearSize, Gravity.END | Gravity.CENTER_VERTICAL));
            searchFrame.addView(clearButton);
            containerLayout.addView(searchFrame);

            AlertDialog.Builder builder = new AlertDialog.Builder(parent, resourceProvider);
            builder.setView(containerLayout);
            builder.setNegativeButton(getString(R.string.Close), null);
            final AlertDialog dialog = builder.create();
            dialog.setOnShowListener(d -> {
                try {
                    searchField.requestFocus();
                    AndroidUtilities.showKeyboard(searchField);
                } catch (Exception ignore) {
                }
            });

            RecyclerListView searchListView = new RecyclerListView(parent);
            searchListView.setOverScrollMode(OVER_SCROLL_NEVER);
            searchListView.setLayoutManager(new LinearLayoutManager(parent, LinearLayoutManager.VERTICAL, false));

            var adapter = new RecyclerListView.SelectionAdapter() {
                @Override
                public boolean isEnabled(RecyclerView.ViewHolder holder) {
                    return true;
                }

                @NonNull
                @Override
                public RecyclerListView.Holder onCreateViewHolder(@NonNull ViewGroup parent1, int viewType) {
                    View view = new SettingsSearchCell(parent);
                    view.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
                    return new RecyclerListView.Holder(view);
                }

                @Override
                public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                    SettingsSearchCell cell = (SettingsSearchCell) holder.itemView;
                    SettingsSearchResult r = filtered.get(position);
                    String[] path = r.path2 != null ? new String[]{r.path1, r.path2} : new String[]{r.path1};
                    CharSequence titleToSet = r.searchTitle == null ? "" : r.searchTitle;
                    String q = currentQuery[0];
                    if (q != null && !q.isEmpty() && titleToSet.length() > 0) {
                        SpannableStringBuilder ss = new SpannableStringBuilder(titleToSet);
                        String lower = titleToSet.toString().toLowerCase();
                        String[] parts = q.split("\\s+");
                        int highlightColor = getThemedColor(Theme.key_windowBackgroundWhiteBlueText4);
                        for (String p : parts) {
                            if (p.isEmpty()) continue;
                            int idx = 0;
                            while (true) {
                                int found = lower.indexOf(p, idx);
                                if (found == -1) break;
                                try {
                                    ss.setSpan(new ForegroundColorSpan(highlightColor), found, found + p.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                                } catch (Exception ignore) {
                                }
                                idx = found + p.length();
                            }
                        }
                        titleToSet = ss;
                    }
                    cell.setTextAndValueAndIcon(titleToSet, path, r.iconResId, position < filtered.size() - 1);
                }

                @Override
                public int getItemCount() {
                    return filtered.size();
                }
            };

            searchListView.setAdapter(adapter);
            searchListView.setOnItemClickListener((v, position) -> {
                if (position < 0 || position >= filtered.size()) return;
                SettingsSearchResult r = filtered.get(position);
                try {
                    if (r.openRunnable != null) r.openRunnable.run();
                } catch (Exception ignore) {
                }
                dialog.dismiss();
            });

            containerLayout.addView(searchListView, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

            searchField.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @SuppressLint("NotifyDataSetChanged")
                @Override
                public void afterTextChanged(Editable s) {
                    String q = s.toString().toLowerCase().trim();
                    currentQuery[0] = q;
                    filtered.clear();
                    if (q.isEmpty()) {
                        filtered.addAll(results);
                    } else {
                        String[] parts = q.split("\\s+");
                        for (SettingsSearchResult item : results) {
                            String title = item.searchTitle == null ? "" : item.searchTitle.toLowerCase();
                            boolean ok = true;
                            for (String p : parts) {
                                if (!title.contains(p)) {
                                    ok = false;
                                    break;
                                }
                            }
                            if (ok) filtered.add(item);
                        }
                    }
                    adapter.notifyDataSetChanged();
                    searchIcon.setVisibility(q.length() > 20 ? View.GONE : View.VISIBLE);
                    clearButton.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
                }
            });

            clearButton.setOnClickListener(v -> {
                searchField.setText("");
                searchField.requestFocus();
                AndroidUtilities.showKeyboard(searchField);
            });
            clearButton.setVisibility(View.GONE);

            showDialog(dialog);
        } catch (Exception ignore) {
        }
    }

    /**
     * MeeroX: one capsule behind the search and overflow buttons.
     *
     * ActionBar measures its menu at the full bar height, so the background is
     * drawn centred at the control size instead of filling the view.
     */
    private void meeroGroupHeaderButtons(ActionBarMenu menu) {
        if (menu == null) {
            return;
        }
        try {
            if (!tw.nekomimi.nekogram.NekoConfig.meeroDialogsStyle.Bool()) {
                return;
            }
        } catch (Throwable e) {
            return;
        }
        final int size = AndroidUtilities.dp(48);
        final int tint = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        final int bg = androidx.core.graphics.ColorUtils.setAlphaComponent(tint, 26);
        menu.setGlassMode(true);
        menu.setBackground(new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint paint =
                    new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.RectF r = new android.graphics.RectF();

            @Override
            public void draw(@NonNull android.graphics.Canvas canvas) {
                final android.graphics.Rect b = getBounds();
                final int top = b.top + (b.height() - size) / 2;
                r.set(b.left, top, b.right, top + size);
                paint.setColor(bg);
                canvas.drawRoundRect(r, size / 2f, size / 2f, paint);
            }

            @Override
            public void setAlpha(int alpha) {
                paint.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(android.graphics.ColorFilter cf) {
                paint.setColorFilter(cf);
            }

            @Override
            public int getOpacity() {
                return android.graphics.PixelFormat.TRANSLUCENT;
            }
        });
    }

    // MeeroX v130 (user-requested): the sections hub joins the fixed
    // glass design; icon tiles survive via the glass skin pass.
    @Override
    protected boolean meeroGlassScreen() {
        return true;
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.NekoSettings);
    }

    @SuppressLint("ApplySharedPref")
    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (newsTabRow >= 0 && position == newsTabRow) {
            boolean enabled = NekoConfig.meeroNewsTab.toggleConfigBool();
            if (view instanceof org.telegram.ui.Cells.TextCheckCell) {
                ((org.telegram.ui.Cells.TextCheckCell) view).setChecked(enabled);
            }
            if (parentLayout != null) parentLayout.rebuildFragments(0);
            return;
        }

        if (iosRowsMode) {
            for (int i = 0; i < organizedRows.length; i++) {
                if (position >= 0 && position == organizedRows[i]) { presentFragment(new NekoSettingsActivity(i + 1)); return; }
            }
            if (position == generalRow) { presentFragment(new NekoGeneralSettingsActivity(organizedCategory)); return; }
        }

        if (position == meeroRow) {
            presentFragment(new MeeroSettingsActivity());
        } else if (position == autoReplyRow) {
            presentFragment(new MeeroAutoReplyActivity());
        } else if (position == autoPostRow) {
            presentFragment(new MeeroAutoPostActivity());
        } else if (position == userBotRow) {
            presentFragment(new MeeroUserBotActivity());
        } else if (position == activityStatsRow) {
            presentFragment(new MeeroActivityStatsActivity());
        } else if (position == watchRow) {
            presentFragment(new MeeroWatchActivity());
        } else if (position == hunterRow) {
            presentFragment(new MeeroDeleteHunterActivity());
        } else if (position == keywordRow) {
            presentFragment(new MeeroKeywordAlertActivity());
        } else if (position == mixerRow) {
            presentFragment(new MeeroThemeMixerActivity());
        } else if (position == onceGuardRow) {
            // MeeroX v109: legal/religious consent first (user-requested) -
            // "موافق" opens the screen and is remembered; any declined entry
            // re-shows the sheet on the next visit.
            tw.nekomimi.nekogram.MeeroOnceGuard.ensureConsentDialog(this,
                    () -> presentFragment(new MeeroOnceGuardActivity()), false);
        } else if (position == lockRow) {
            presentFragment(new MeeroChatLockActivity());
        } else if (position == chatRow) {
            presentFragment(new NekoChatSettingsActivity());
        } else if (position == generalRow) {
            presentFragment(new NekoGeneralSettingsActivity());
        } else if (position == passcodeRow) {
            presentFragment(new NekoPasscodeSettingsActivity());
        } else if (position == experimentRow) {
            presentFragment(new NekoExperimentalSettingsActivity());
        } else if (position == fontsRow) {
            presentFragment(new MeeroFontSlotsActivity());
        } else if (position == translatorRow) {
            presentFragment(new NekoTranslatorSettingsActivity());
        } else if (position == aboutRow) {
            presentFragment(new NekoAboutActivity());
        } else if (position == importSettingsRow) {
            if (Build.VERSION.SDK_INT >= 33) {
                openFilePicker();
            } else {
                DocumentSelectActivity activity = getDocumentSelectActivity(getParentActivity());
                if (activity != null) {
                    presentFragment(activity);
                }
            }
        } else if (position == resetSettingsRow) {
            AlertUtil.showConfirm(getParentActivity(),
                    getString(R.string.ResetSettingsAlert),
                    R.drawable.msg_reset,
                    getString(R.string.Reset),
                    true,
                    () -> {
                        ApplicationLoader.applicationContext.getSharedPreferences("nekocloud", Activity.MODE_PRIVATE).edit().clear().commit();
                        ApplicationLoader.applicationContext.getSharedPreferences("nekox_config", Activity.MODE_PRIVATE).edit().clear().commit();
                        NekoConfig.getPreferences().edit().clear().commit();
                        AppRestartHelper.triggerRebirth(getParentActivity(), new Intent(getParentActivity(), LaunchActivity.class));
                    });
        } else if (position == exportSettingsRow) {
            SettingsBackupHelper.backupSettings(getParentActivity(), resourceProvider);
        } else if (position == appRestartRow) {
            AppRestartHelper.triggerRebirth(getParentActivity(), new Intent(getParentActivity(), LaunchActivity.class));
        }
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            if (type == TYPE_IOS_HERO || type == TYPE_IOS_FOOTER) {
                return new RecyclerListView.Holder(createIosHero(parent.getContext(), type == TYPE_IOS_FOOTER));
            }
            if (iosRowsMode && type == TYPE_TEXT) {
                View row = new IosLinkCell(parent.getContext());
                row.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
                return new RecyclerListView.Holder(row);
            }
            if (iosRowsMode && type == TYPE_SHADOW) {
                View gap = new View(parent.getContext());
                gap.setLayoutParams(new RecyclerView.LayoutParams(-1, dp(8)));
                return new RecyclerListView.Holder(gap);
            }
            return super.onCreateViewHolder(parent, type);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position, boolean partial) {
            int viewType = holder.getItemViewType();
            switch (viewType) {
                case TYPE_CHECK: {
                    if (position == newsTabRow) {
                        ((org.telegram.ui.Cells.TextCheckCell) holder.itemView).setTextAndCheck(
                                getString(R.string.MeeroNewsTab), NekoConfig.meeroNewsTab.Bool(), false);
                    }
                    break;
                }

                case TYPE_HEADER: {
                    final tw.nekomimi.nekogram.ui.cells.HeaderCell header =
                            (tw.nekomimi.nekogram.ui.cells.HeaderCell) holder.itemView;
                    if (position == organizedDataHeader) {
                        header.setText(getString(R.string.MeeroGroupData));
                    } else if (position == organizedAboutHeader) {
                        header.setText(getString(R.string.MeeroGroupAbout));
                    } else if (position == meeroHeaderCategories) {
                        header.setText(iosRowsMode ? getString(R.string.MeeroGroupCustomization) : MeeroStrings.s(225));
                    } else if (position == meeroHeaderData) {
                        header.setText(iosRowsMode ? getString(R.string.MeeroGroupPrivacy) : MeeroStrings.s(226));
                    } else if (position == meeroHeaderInfo) {
                        header.setText(iosRowsMode ? getString(R.string.MeeroGroupTools) : MeeroStrings.s(227));
                    }
                    if (iosRowsMode) {
                        header.setPadding(dp(16), dp(4), dp(16), 0);
                        header.setHeight(24);
                        header.getTextView().setTextSize(12);
                    }
                    break;
                }
                case TYPE_SHADOW: {
                    holder.itemView.setBackground(Theme.getThemedDrawable(mContext, R.drawable.greydivider, Theme.key_windowBackgroundGrayShadow));
                    break;
                }
                case TYPE_TEXT: {
                    TextCell textCell = (TextCell) holder.itemView;
                    if (textCell instanceof IosLinkCell) {
                        ((IosLinkCell) textCell).setCategorySubtitle(null);
                        textCell.getTextView().setTextSize(14);
                        textCell.getImageView().setScaleX(0.85f);
                        textCell.getImageView().setScaleY(0.85f);
                    }
                    if (iosRowsMode && organizedCategory == 0) {
                        int[] icons = {R.drawable.msg_theme, R.drawable.msg_discussion, R.drawable.msg_permissions, R.drawable.msg_stats_solar, R.drawable.msg_photo_settings_solar, R.drawable.msg_download_solar, R.drawable.ic_translate};
                        for (int i = 0; i < organizedRows.length; i++) {
                            if (position == organizedRows[i]) { textCell.setTextAndIcon(getString(CATEGORY_TITLES[i]), icons[i], true); ((IosLinkCell) textCell).setCategorySubtitle(getString(CATEGORY_SUBTITLES[i])); return; }
                        }
                    }

                    if (position == meeroRow) {
                        textCell.setTextAndIcon(MeeroStrings.s(230), R.drawable.msg_photo_settings_solar, true);
                    } else if (position == autoReplyRow) {
                        textCell.setTextAndIcon(MeeroStrings.s(26), R.drawable.input_reply_solar, true);
                    } else if (position == autoPostRow) {
                        textCell.setTextAndIcon(getString(R.string.AutoPostTitle), R.drawable.input_forward_solar, true);
                    } else if (position == userBotRow) {
                        textCell.setTextAndIcon(org.telegram.messenger.LocaleController.getString(R.string.HmsaUserbot), R.drawable.input_reply_solar, true);
                    } else if (position == activityStatsRow) {
                        textCell.setTextAndIcon(MeeroStrings.s(254), R.drawable.msg_stats_solar, true);
                    } else if (position == watchRow) {
                        textCell.setTextAndIcon(MeeroStrings.s(313), R.drawable.msg_views_solar, true);
                    } else if (position == hunterRow) {
                        textCell.setTextAndIcon(MeeroStrings.s(128), R.drawable.baseline_delete_forever_24, true);
                    } else if (position == keywordRow) {
                        textCell.setTextAndIcon(MeeroStrings.s(162), R.drawable.msg_search_solar, true);
                    } else if (position == mixerRow) {
                        textCell.setTextAndIcon(MeeroStrings.s(336), R.drawable.filter_palette_solar, true);
                    } else if (position == onceGuardRow) {
                        textCell.setTextAndIcon(getString(R.string.MeeroOnceTitle), R.drawable.msg_download_solar, true);
                    } else if (position == lockRow) {
                        textCell.setTextAndIcon(MeeroStrings.s(64), R.drawable.baseline_lock_base_24, true);
                    } else if (position == chatRow) {
                        textCell.setTextAndIcon(getString(R.string.Chat), R.drawable.msg_discussion, true);
                    } else if (position == generalRow) {
                        textCell.setTextAndIcon(iosRowsMode ? getString(CATEGORY_TITLES[organizedCategory - 1]) : getString(R.string.General), R.drawable.msg_theme, true);
                    } else if (position == translatorRow) {
                        textCell.setTextAndIcon(getString(R.string.TranslatorSettings), R.drawable.ic_translate, true);
                    } else if (position == passcodeRow) {
                        textCell.setTextAndIcon(getString(R.string.PasscodeNeko), R.drawable.msg_permissions, true);
                    } else if (position == experimentRow) {
                        textCell.setTextAndIcon(getString(R.string.Experimental), R.drawable.msg_fave, true);
                    } else if (position == fontsRow) {
                        textCell.setTextAndValueAndIcon(MeeroStrings.s(97), tw.nekomimi.nekogram.MeeroFonts.displayNameOf(tw.nekomimi.nekogram.MeeroFonts.getSlot(tw.nekomimi.nekogram.MeeroFonts.SLOT_REGULAR)), R.drawable.msg_photo_text_regular, true);
                    } else if (position == importSettingsRow) {
                        textCell.setTextAndIcon(getString(R.string.ImportSettings), R.drawable.import_solar, true);
                    } else if (position == exportSettingsRow) {
                        textCell.setTextAndIcon(getString(R.string.BackupSettings), R.drawable.export_solar, true);
                    } else if (position == resetSettingsRow) {
                        textCell.setTextAndIcon(getString(R.string.ResetSettings), R.drawable.msg_reset_solar, true);
                    } else if (position == appRestartRow) {
                        textCell.setTextAndIcon(getString(R.string.RestartApp), R.drawable.msg_retry_solar, true);
                    } else if (position == aboutRow) {
                        textCell.setTextAndIcon(getString(R.string.About), R.drawable.msg_info, true);
                    }
                    break;
                }

            }
        }

        @Override
        public int getItemViewType(int position) {
            if (newsTabRow >= 0 && position == newsTabRow) return TYPE_CHECK;
            if (position >= 0 && (position == organizedDataHeader || position == organizedAboutHeader)) return TYPE_HEADER;
            if (position >= 0 && position == organizedAboutGap) return TYPE_SHADOW;
            if (iosRowsMode && position >= 0) for (int row : organizedRows) if (row == position) return TYPE_TEXT;
            if (position >= 0 && position == iosHeroRow) return TYPE_IOS_HERO;
            if (position >= 0 && position == iosFooterRow) return TYPE_IOS_FOOTER;
            if (position >= 0 && (position == iosGapOne || position == iosGapTwo || position == iosGapThree)) return TYPE_SHADOW;
            if (position != -1 && (position == meeroHeaderCategories
                    || position == meeroHeaderData || position == meeroHeaderInfo)) {
                return TYPE_HEADER;
            }
            if (position == categoriesEndRow || position == nSettingsEndRow) {
                return TYPE_SHADOW;
            } else if (position == meeroRow ||
                    position == chatRow || position == generalRow || position == passcodeRow || position == experimentRow || position == translatorRow ||
                    position == autoReplyRow || position == autoPostRow || position == userBotRow ||
                    position == activityStatsRow || position == watchRow || position == hunterRow ||
                    position == keywordRow || position == mixerRow ||
                    position == onceGuardRow || position == lockRow ||
                    position == fontsRow ||
                    position == importSettingsRow || position == exportSettingsRow || position == resetSettingsRow || position == appRestartRow ||
                    position == aboutRow) {
                return TYPE_TEXT;
            }
            return TYPE_SHADOW;
        }
    }

    private DocumentSelectActivity getDocumentSelectActivity(Activity parent) {
        try {
            if (parent.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                parent.requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, BasePermissionsActivity.REQUEST_CODE_EXTERNAL_STORAGE);
                return null;
            }
        } catch (Throwable ignore) {
        }
        DocumentSelectActivity fragment = new DocumentSelectActivity(false);
        fragment.setMaxSelectedFiles(1);
        fragment.setAllowPhoto(false);
        fragment.setDelegate(new DocumentSelectActivity.DocumentSelectActivityDelegate() {
            @Override
            public void didSelectFiles(DocumentSelectActivity activity, ArrayList<String> files, String caption, boolean notify, int scheduleDate) {
                activity.finishFragment();
                SettingsBackupHelper.importSettings(parent, new File(files.get(0)));
            }

            @Override
            public void didSelectPhotos(ArrayList<SendMessagesHelper.SendingMediaInfo> photos, boolean notify, int scheduleDate) {
            }

            @Override
            public void startDocumentSelectActivity() {
            }
        });
        return fragment;
    }

    private void openFilePicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("application/json");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(intent, 21);
        } catch (android.content.ActivityNotFoundException ex) {
            AlertUtil.showSimpleAlert(getParentActivity(), ex);
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode == 21 && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                File cacheDir = AndroidUtilities.getCacheDir();
                String tempFile = UUID.randomUUID().toString().replace("-", "") + ".nekox-settings.json";
                File file = new File(cacheDir.getPath(), tempFile);
                try {
                    final InputStream inputStream = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri);
                    if (inputStream != null) {
                        OutputStream outputStream = new FileOutputStream(file);
                        final byte[] buffer = new byte[4 * 1024];
                        int read;
                        while ((read = inputStream.read(buffer)) != -1) {
                            outputStream.write(buffer, 0, read);
                        }
                        inputStream.close();
                        outputStream.flush();
                        outputStream.close();
                        SettingsBackupHelper.importSettings(getParentActivity(), file);
                    }
                } catch (Exception ignore) {
                }
            }
            super.onActivityResultFragment(requestCode, resultCode, data);
        }
    }
}
