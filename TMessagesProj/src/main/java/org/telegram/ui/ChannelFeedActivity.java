/*
 * Channel feed integration for MeeroX.
 * Feed data engine adapted from exteraGram, Copyright exteraGram 2022-2026.
 * GPL-3.0-or-later; see EXTERAGRAM_IMPORTED_TERMS.md. Modified UI, no endorsement.
 */
package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Bundle;
import android.text.style.CharacterStyle;
import android.text.style.URLSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.exteragram.messenger.feed.FeedConfig;
import com.exteragram.messenger.feed.FeedController;
import com.exteragram.messenger.feed.FeedChatIntegration;
import com.exteragram.messenger.feed.FeedMessageUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.ChatMessageSharedResources;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.Components.ShareAlert;
import java.util.LinkedHashMap;
import java.util.Collections;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Cells.ChatActionCell;
import org.telegram.ui.Components.ChatSearchTabs;
import org.telegram.ui.Components.chat.layouts.ChatActivitySideControlsButtonsLayout;
import org.telegram.ui.Components.ChatAvatarContainer;
import org.telegram.ui.Components.AvatarDrawable;
import com.exteragram.messenger.feed.ui.FeedCategoryTabsView;
import com.exteragram.messenger.feed.ui.FeedCategoryEditActivity;
import com.exteragram.messenger.feed.ui.FeedChannelsActivity;
import com.exteragram.messenger.feed.FeedUiPreferences;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ReactionsContainerLayout;
import org.telegram.ui.Components.Reactions.ReactionsLayoutInBubble;

/**
 * An isolated host for the upstream multi-channel feed engine. Native cells and
 * actions always receive a separate real-ID message. Synthetic feed IDs are only
 * RecyclerView identities and are never submitted to Telegram APIs.
 */
public class ChannelFeedActivity extends BaseFragment implements MainTabsActivity.TabFragmentDelegate, NotificationCenter.NotificationCenterDelegate, FeedChatIntegration.Host {
    private FeedController feed;
    private RecyclerListView list;
    private LinearLayoutManager layout;
    private FeedCategoryTabsView categoryTabs;
    private ChatSearchTabs categoryTabsHost;
    private ChatAvatarContainer feedHeader;
    // Feed message IDs are only unique within a source channel.
    private final LinkedHashMap<String, MessageObject> selectedPosts = new LinkedHashMap<>();
    private TextView selectedCount;
    private TextView forwardSelectionButton;
    private ActionBarMenuItem copySelectionItem;
    private ActionBarMenuItem forwardSelectionItem;

    private FeedChatIntegration integration;
    private ChatActivitySideControlsButtonsLayout pageDown;
    private int nextRowStableId = 1;
    private final HashMap<Integer, Integer> dateStableIds = new HashMap<>();
    private int displayedTimeline = -1;
    private FeedAdapter adapter;
    private ChatMessageSharedResources sharedResources;
    private int bottomInset;
    private int playerInset;
    private final ArrayList<MessageObject> rows = new ArrayList<>();
    private final HashMap<String, MessageObject> nativeMessages = new HashMap<>();
    private final HashSet<Long> requestedChatInfo = new HashSet<>();
    private int loadIndex;
    private boolean destroyed;
    private boolean resumed;
    private boolean active;
    private boolean failed;
    private boolean restoreScroll = true;
    private boolean refreshPending;
    private final int[] events = {NotificationCenter.messagesDidLoad, NotificationCenter.feedNeedReload,
            NotificationCenter.didReceiveNewMessages, NotificationCenter.replaceMessagesObjects,
            NotificationCenter.didUpdateReactions, NotificationCenter.messagesDeleted, NotificationCenter.historyCleared, NotificationCenter.messagePlayingDidStart,
            NotificationCenter.messagePlayingDidReset, NotificationCenter.messagePlayingPlayStateChanged,
            NotificationCenter.messagePlayingProgressDidChanged, NotificationCenter.appDidLogout, NotificationCenter.didUpdateMessagesViews};
    private final Runnable refreshRunnable = new Runnable() {
        @Override public void run() {
            refreshPending = false;
            if (destroyed || !resumed) return;
            if (feed.isLoading()) { scheduleRefresh(); return; }
            if (feed.getStore().isEmpty()) feed.loadInitial(classGuid, loadIndex++);
            else feed.loadNewer(classGuid, loadIndex++);
            updateRows();
        }
    };

    @Override public boolean onFragmentCreate() {
        if (!super.onFragmentCreate()) return false;
        feed = FeedController.getInstance(currentAccount);
        for (int event : events) getNotificationCenter().addObserver(this, event);
        return true;
    }

    @Override public View createView(Context context) {
        boolean insideMainTabs = getParentLayout() != null && getParentLayout().getLastFragment() instanceof MainTabsActivity;
        actionBar.setBackButtonImage(insideMainTabs ? 0 : R.drawable.ic_ab_back);
        actionBar.setAlignGlassToContent(true);
        actionBar.setTitle(null);
        feedHeader = new ChatAvatarContainer(context, this, false, getResourceProvider()) {
            @Override public int getVisualWidth() {
                // Feed is a persistent tab header, not an adaptive contact-name pill.
                // Fill the space allocated to the title up to the separate action capsule.
                return getMeasuredWidth();
            }
        };
        feedHeader.setActionBar(actionBar);
        feedHeader.setGlassMode();
        feedHeader.setOccupyStatusBar(actionBar.getOccupyStatusBar());
        feedHeader.setTitle(getString(R.string.MeeroChannelFeed));
        AvatarDrawable feedAvatar = new AvatarDrawable();
        feedAvatar.setInfo(getUserConfig().getClientUserId());
        feedAvatar.setAvatarType(AvatarDrawable.AVATAR_TYPE_SAVED);
        feedAvatar.setCustomIcon(context.getResources().getDrawable(R.drawable.ic_feed_filled).mutate());
        feedHeader.getAvatarImageView().setImageDrawable(feedAvatar);
        actionBar.addView(feedHeader, 0, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT, insideMainTabs ? 12 : 52, 0, 108, 0));
        actionBar.setChatAvatarContainer(feedHeader);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) {
                    if (!selectedPosts.isEmpty()) clearPostSelection(); else finishFragment();
                }
                else if (id == 10) copyPostSelection();
                else if (id == 11) forwardPostSelection();
                else if (id == 1) openFeedSettings();
                else if (id == 2) showMarkAllReadDialog();
            }
        });
        actionBar.createMenu().addItem(2, R.drawable.msg_markread).setContentDescription(getString(R.string.MeeroFeedMarkRead));
        actionBar.createMenu().addItem(1, R.drawable.msg_settings).setContentDescription(getString(R.string.MeeroFeedSettings));
        ActionBarMenu selectionMenu = actionBar.createActionMode();
        selectedCount = new TextView(context);
        selectedCount.setTextSize(18);
        selectedCount.setGravity(Gravity.CENTER_VERTICAL);
        selectedCount.setTextColor(getThemedColor(Theme.key_actionBarActionModeDefaultIcon));
        selectionMenu.addView(selectedCount, new android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        copySelectionItem = selectionMenu.addItem(10, R.drawable.msg_copy);
        copySelectionItem.setContentDescription(getString(R.string.Copy));
        forwardSelectionItem = selectionMenu.addItem(11, R.drawable.msg_forward);
        forwardSelectionItem.setContentDescription(getString(R.string.Forward));
        FrameLayout root = new FrameLayout(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                if (list != null) {
                    int top = ActionBar.getCurrentActionBarHeight() + dp(6) + (actionBar.getOccupyStatusBar() ? AndroidUtilities.statusBarHeight : 0);
                    list.setPadding(0, top + dp(56), 0, Math.max(dp(112), bottomInset + dp(92)) + playerInset + (selectedPosts.isEmpty() ? 0 : dp(56)));
                    if (forwardSelectionButton != null) {
                        FrameLayout.LayoutParams forwardParams = (FrameLayout.LayoutParams) forwardSelectionButton.getLayoutParams();
                        forwardParams.bottomMargin = Math.max(dp(92), bottomInset + dp(72)) + playerInset;
                    }
                    if (pageDown != null) {
                        FrameLayout.LayoutParams controls = (FrameLayout.LayoutParams) pageDown.getLayoutParams();
                        controls.bottomMargin = Math.max(dp(92), bottomInset + dp(72)) + playerInset;
                    }
                    if (categoryTabsHost != null) {
                        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) categoryTabsHost.getLayoutParams();
                        lp.topMargin = top;
                    }
                }
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        sharedResources = new ChatMessageSharedResources(context);
        fragmentView = root;
        android.graphics.drawable.Drawable wallpaper = Theme.getCachedWallpaperNonBlocking();
        if (wallpaper != null) root.setBackground(wallpaper.getConstantState() == null ? wallpaper : wallpaper.getConstantState().newDrawable().mutate());
        else root.setBackgroundColor(getThemedColor(Theme.key_chat_wallpaper));
        list = new RecyclerListView(context, getResourceProvider());
        list.setClipToPadding(false);
        list.setPadding(0, dp(6), 0, dp(112)); // Capsule/mini-player clearance; tab count is unchanged.
        // FeedStore is newest-first; reverse layout places the newest post at the bottom, like exteraGram.
        layout = new LinearLayoutManager(context, RecyclerView.VERTICAL, true);
        list.setLayoutManager(layout);
        list.setItemAnimator(null);
        restoreScroll = true;
        adapter = new FeedAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((view, position) -> {
            if (position < rows.size()) {
                if (!selectedPosts.isEmpty() && FeedMessageUtils.isPostRow(rows.get(position))) togglePostSelection(nativeMessage(rows.get(position)));
                return;
            }
            if (feed.isLoading()) return;
            failed = false;
            if (rows.isEmpty()) { feed.loadInitial(classGuid, loadIndex++); updateRows(); }
            else loadOlder();
        });
        list.setOnItemLongClickListener((view, position) -> {
            if (position >= rows.size() || !FeedMessageUtils.isPostRow(rows.get(position))) return false;
            togglePostSelection(nativeMessage(rows.get(position)));
            return true;
        });
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy < 0 && layout.findLastVisibleItemPosition() >= rows.size() - 5) list.post(ChannelFeedActivity.this::loadOlder);
                if (integration != null) integration.onScrolled(dy);
                if (resumed) markVisibleRead();
            }
            @Override public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int state) {
                if (state == RecyclerView.SCROLL_STATE_IDLE && resumed) {
                    markVisibleRead(); integration.onScrollAnimationFinished();
                }
            }
        });
        root.addView(list, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        integration = new FeedChatIntegration(currentAccount, this, true);
        // Reuse the ordinary-chat control: identical arrow, glass, count and visibility animation.
        pageDown = new ChatActivitySideControlsButtonsLayout(context, getResourceProvider(),
                org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl.topPanelChatActivity(getResourceProvider()),
                getBaseSimpleGlass().factory);
        pageDown.setGravity(Gravity.RIGHT | Gravity.BOTTOM);
        pageDown.setOnClickListener((buttonId, view) -> {
            if (buttonId == ChatActivitySideControlsButtonsLayout.BUTTON_PAGE_DOWN) {
                if (!integration.scrollToUnreadDividerIfAbove()) list.smoothScrollToPosition(0);
            }
        });
        root.addView(pageDown, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 8, 0, 8, 112));
        forwardSelectionButton = new TextView(context);
        forwardSelectionButton.setText(getString(R.string.Forward));
        forwardSelectionButton.setTextSize(16);
        forwardSelectionButton.setGravity(Gravity.CENTER);
        forwardSelectionButton.setTextColor(getThemedColor(Theme.key_dialogTextBlue));
        forwardSelectionButton.setBackground(Theme.createRoundRectDrawable(dp(24), getThemedColor(Theme.key_dialogBackground)));
        forwardSelectionButton.setVisibility(View.GONE);
        forwardSelectionButton.setOnClickListener(v -> forwardPostSelection());
        root.addView(forwardSelectionButton, LayoutHelper.createFrame(184, 48, Gravity.RIGHT | Gravity.BOTTOM, 12, 0, 12, 112));
        categoryTabsHost = new ChatSearchTabs(context);
        categoryTabsHost.setBackground(Theme.createRoundRectDrawable(dp(24), getThemedColor(Theme.key_chat_inBubble)));
        categoryTabs = new FeedCategoryTabsView(context, this, currentAccount, getResourceProvider(), new FeedCategoryTabsView.Delegate() {
            @Override public void onCategorySelected(int id) {
                clearPostSelection();
                saveScroll();
                if (feed.selectCategory(id)) {
                    feed.activateSelectedTimeline();
                    restoreScroll = true;
                    feed.loadInitial(classGuid, loadIndex++);
                    updateRows();
                }
            }
            @Override public void onCreateCategory() { presentFragment(new FeedCategoryEditActivity(0, true)); }
            @Override public void onEditCategory(FeedConfig.Category category) { presentFragment(new FeedCategoryEditActivity(category.getId(), false)); }
            @Override public void onHideCategory(FeedConfig.Category category) {
                FeedConfig.getInstance(currentAccount).setCategoryHidden(category.getId(), true);
                feed.notifyCategoriesChanged(); feed.activateSelectedTimeline(); applyFilterChange();
            }
            @Override public void onDeleteCategory(FeedConfig.Category category) {
                FeedCategoryEditActivity.showDeleteDialog(ChannelFeedActivity.this, category, () -> {
                    feed.activateSelectedTimeline(); applyFilterChange();
                });
            }
        });
        categoryTabs.attachTo(categoryTabsHost);
        categoryTabsHost.setShown(1f);
        root.addView(categoryTabsHost, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 50, Gravity.TOP, 7, 0, 7, 0));
        getBaseSimpleGlass().setViews(root, list, actionBar, getResourceProvider());
        actionBar.setupGlass(getBaseSimpleGlass().factory, org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl.topPanelChatActivity(getResourceProvider()));
        actionBar.setCenterTitleAndGlass(false);
        actionBar.doNotDrawCenterGlass = false;
        actionBar.setMenuGlass(getBaseSimpleGlass().menuFactory, getBaseSimpleGlass().menuGlassSource);


        if (!active) { feed.setUiActive(true); active = true; }
        updateRows();
        feed.loadInitial(classGuid, loadIndex++);
        updateRows();
        return root;
    }

    @Override public void onResume() {
        super.onResume();
        if (!resumed) { resumed = true; feed.setUiResumed(true); }
        feed.activateSelectedTimeline();
        feed.applyConfigChange(ignored -> {
            if (!destroyed) { feed.loadInitial(classGuid, loadIndex++); updateRows(); }
        });
        integration.setViewportActive(true);
        integration.onHostResumed();
        feed.refreshReadState(() -> { if (!destroyed) { updateRows(); integration.onReadStateRefreshed(); } });
        updateRows();
        scheduleRefresh();
    }

    @Override public void onPause() {
        saveScroll();
        if (integration != null) integration.setViewportActive(false);
        if (resumed) { resumed = false; feed.setUiResumed(false); }
        AndroidUtilities.cancelRunOnUIThread(refreshRunnable);
        refreshPending = false;
        super.onPause();
    }

    @Override public void onFragmentDestroy() {
        destroyed = true;
        saveScroll();
        if (integration != null) integration.destroy();
        if (resumed) { resumed = false; feed.setUiResumed(false); }
        if (active) { feed.setUiActive(false); active = false; }
        AndroidUtilities.cancelRunOnUIThread(refreshRunnable);
        for (int event : events) getNotificationCenter().removeObserver(this, event);
        nativeMessages.clear();
        super.onFragmentDestroy();
    }

    @Override public void onParentScrollToTop() {
        if (list != null) list.smoothScrollToPosition(0);
        scheduleRefresh();
    }

    @Override public void onParentTabAppear() { scheduleRefresh(); }

    @Override public boolean isSupportEdgeToEdge() { return true; }

    @Override public void onInsets(int left, int top, int right, int bottom) {
        bottomInset = bottom;
        if (fragmentView != null) fragmentView.requestLayout();
    }

    @Override public void setMiniPlayerInset(float inset, int padding) {
        playerInset = Math.max(0, padding);
        if (fragmentView != null) fragmentView.requestLayout();
    }

    private void scheduleRefresh() {
        if (destroyed || refreshPending) return;
        refreshPending = true;
        AndroidUtilities.runOnUIThread(refreshRunnable, 350);
    }

    private void loadOlder() {
        if (destroyed || feed.isLoading() || feed.getStore().isEndReached()) return;
        failed = false;
        feed.loadMore(classGuid, loadIndex++);
        updateRows();
    }

    private void updateRows() {
        if (destroyed || adapter == null || integration == null) return;
        if (list.isComputingLayout()) { list.post(this::updateRows); return; }
        boolean followNewest = !restoreScroll && !list.canScrollVertically(1);
        if (displayedTimeline != feed.getActiveTimelineId() || restoreScroll) {
            displayedTimeline = feed.getActiveTimelineId();
            rows.clear();
            nativeMessages.clear();
            integration.resetUiState(true);
            adapter.notifyDataSetChanged();
            restoreScroll = false;
        }
        // Keep controller replacements (edits/reactions) while preserving upstream row identity and anchors.
        for (int i = 0; i < rows.size(); i++) {
            MessageObject row = rows.get(i);
            if (!FeedMessageUtils.isPostRow(row)) continue;
            MessageObject latest = feed.getMessage(row.getDialogId(), row.getRealId());
            if (latest != null && latest != row) rows.set(i, latest);
        }
        nativeMessages.clear();
        boolean hasPost = false;
        for (MessageObject row : rows) if (FeedMessageUtils.isPostRow(row)) { hasPost = true; break; }
        if (!hasPost) {
            rows.clear();
            ArrayList<MessageObject> initial = feed.getStore().getVisibleMessages();
            for (int i = 0; i < initial.size(); i++) {
                MessageObject row = initial.get(i);
                materializeRow(row); rows.add(row);
                if (i + 1 == initial.size() || initial.get(i + 1).dateKeyInt != row.dateKeyInt) {
                    rows.add(FeedMessageUtils.createDateHeader(currentAccount, row, stableIdForDateHeader(row.dateKeyInt)));
                }
            }
        } else {
            integration.reconcileWithStore();
        }
        adapter.notifyDataSetChanged();
        integration.onMessagesLoaded();
        if (feedHeader != null) {
            feedHeader.setTitle(getString(R.string.MeeroChannelFeed));
            feedHeader.setSubtitle(LocaleController.formatPluralString("Channels", Math.max(0, feed.getIncludedChannelCount())));
        }
        if (categoryTabs != null) {
            categoryTabs.setSelectedCategory(feed.getActiveTimelineId()); categoryTabs.update();
        }
        if (followNewest) layout.scrollToPositionWithOffset(0, 0);
        list.post(this::markVisibleRead);
    }

    private void saveScroll() {
        if (integration != null && feed != null) integration.saveScrollPosition(feed.getActiveTimelineId());
    }

    private void markVisibleRead() {
        if (!resumed || list == null || integration == null) return;
        integration.onVisiblePartInvalidated();
        boolean atNewest = !list.canScrollVertically(1);
        for (int i = 0; i < list.getChildCount(); i++) {
            View view = list.getChildAt(i);
            int position = list.getChildAdapterPosition(view);
            if (position < 0 || position >= rows.size()) continue;
            MessageObject row = rows.get(position);
            if (FeedMessageUtils.isPostRow(row) && view.getBottom() > list.getPaddingTop()
                    && view.getTop() < list.getHeight() - list.getPaddingBottom()) {
                integration.onPostCellVisible(row, view.getBottom() <= list.getHeight() - list.getPaddingBottom(), atNewest);
            }
        }
    }

    @Override public ArrayList<MessageObject> getMessages() { return rows; }
    @Override public boolean isListReady() { return list != null && adapter != null; }
    @Override public void notifyMessageRemoved(int i) { adapter.notifyItemRemoved(i); }
    @Override public void notifyMessageInserted(int i) { adapter.notifyItemInserted(i); }
    @Override public void notifyAllMessagesChanged() { adapter.notifyDataSetChanged(); }
    @Override public void scrollToMessage(int i, int offset) { layout.scrollToPositionWithOffset(i, offset); }
    @Override public void scrollToMessageAnimated(int i, int offset) { list.smoothScrollToPosition(i); }
    @Override public int getLastVisibleMessageIndex() {
        int i = layout.findLastVisibleItemPosition(); return i < 0 ? Integer.MIN_VALUE : i;
    }
    @Override public int getNewestVisibleMessageIndex() {
        int i = layout.findFirstVisibleItemPosition(); return i < 0 ? Integer.MIN_VALUE : i;
    }
    @Override public boolean canScrollToNewer() { return list.canScrollVertically(1); }
    @Override public int getDistanceToNewerPx() {
        return list.canScrollVertically(1) ? Math.max(dp(200), list.computeVerticalScrollRange() - list.computeVerticalScrollOffset() - list.computeVerticalScrollExtent()) : 0;
    }
    @Override public boolean isListScrollIdle() { return list.getScrollState() == RecyclerView.SCROLL_STATE_IDLE; }
    @Override public boolean isScrollAnimationRunning() { return list.getScrollState() == RecyclerView.SCROLL_STATE_SETTLING; }
    @Override public void setPagedownCount(int count) { if (pageDown != null) pageDown.setButtonCount(ChatActivitySideControlsButtonsLayout.BUTTON_PAGE_DOWN, count, true); }
    @Override public void setPagedownButtonVisible(boolean visible) { if (pageDown != null) pageDown.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_PAGE_DOWN, visible && selectedPosts.isEmpty(), true); }
    @Override public boolean isPagedownButtonVisible() { return pageDown != null && pageDown.isButtonVisible(ChatActivitySideControlsButtonsLayout.BUTTON_PAGE_DOWN); }
    @Override public void invalidateVisiblePart() { if (list != null) list.post(this::markVisibleRead); }
    @Override public int nextStableId() { return nextRowStableId++; }
    @Override public boolean isFirstLoadComplete() { return !feed.isLoading(); }
    @Override public void reloadFeed() { restoreScroll = true; feed.loadInitial(classGuid, loadIndex++); updateRows(); }
    @Override public void requestOlderFeedPage() { if (list != null) list.post(this::loadOlder); }
    @Override public FeedChatIntegration.ScrollAnchor captureScrollAnchor() {
        if (layout == null) return null;
        for (int i = layout.findFirstVisibleItemPosition(); i >= 0 && i < rows.size(); i++) {
            MessageObject row = rows.get(i);
            View view = layout.findViewByPosition(i);
            if (FeedMessageUtils.isPostRow(row) && view != null) return new FeedChatIntegration.ScrollAnchor(row,
                list.getHeight() - list.getPaddingBottom() - view.getBottom());
        }
        return null;
    }
    @Override public void restoreScrollAnchor(FeedChatIntegration.ScrollAnchor anchor) {
        if (anchor == null) return;
        int i = rows.indexOf(anchor.row);
        if (i >= 0) layout.scrollToPositionWithOffset(i, anchor.offsetTop);
    }
    @Override public void materializeRow(MessageObject row) { row.stableId = nextStableId(); }
    @Override public void dematerializeRow(MessageObject row) { nativeMessages.clear(); }
    @Override public void deleteRows(ArrayList<Integer> ids) {
        HashSet<Integer> deleted = new HashSet<>(ids);
        for (int i = rows.size() - 1; i >= 0; i--) if (FeedMessageUtils.isPostRow(rows.get(i)) && deleted.contains(rows.get(i).getId())) {
            rows.remove(i); adapter.notifyItemRemoved(i);
        }
    }
    @Override public int stableIdForDateHeader(int dateKey) {
        Integer id = dateStableIds.get(dateKey);
        if (id == null) { id = nextStableId(); dateStableIds.put(dateKey, id); }
        return id;
    }
    @Override public void onFeedListChanged() { nativeMessages.clear(); }
    @Override public void showEmptyFeedState() { if (adapter != null) adapter.notifyDataSetChanged(); }
    @Override public void showEmptyFeedProgress() { if (adapter != null) adapter.notifyDataSetChanged(); }
    @Override public BaseFragment getFragment() { return this; }

    private MessageObject nativeMessage(MessageObject source) {
        String key = source.getDialogId() + ":" + source.getRealId();
        MessageObject message = nativeMessages.get(key);
        if (message == null) {
            message = FeedMessageUtils.forNativeActions(currentAccount, source);
            nativeMessages.put(key, message);
        }
        return message;
    }

    private void openOriginal(MessageObject message) {
        if (message == null) return;
        Bundle args = new Bundle();
        args.putLong("chat_id", -message.getDialogId());
        args.putInt("message_id", message.getRealId());
        if (getMessagesController().checkCanOpenChat(args, this)) presentFragment(new ChatActivity(args));
    }

    private void openMedia(MessageObject message) {
        if (message == null) return;
        if ((!message.isPhoto() && !message.isVideo() && !message.isGif()) || message.isSecretMedia()
                || message.hasExtendedMedia() || message.messageOwner.noforwards
                || getMessagesController().isPeerNoForwards(message.getDialogId()) || currentAccount != UserConfig.selectedAccount) {
            openOriginal(message); return;
        }
        PhotoViewer viewer = PhotoViewer.getInstance();
        viewer.setParentActivity(this, getResourceProvider());
        if (!viewer.openPhoto(message, message.getDialogId(), 0, 0, new PhotoViewer.EmptyPhotoViewerProvider(), true)) openOriginal(message);
    }

    private boolean playAudio(MessageObject message) {
        if (message == null) return false;
        if (message.isMusic()) {
            ArrayList<MessageObject> playlist = new ArrayList<>();
            // Native playlist history loaders expect a single source dialog.
            for (MessageObject row : rows) if (row != null && row.getDialogId() == message.getDialogId() && row.isMusic()) playlist.add(nativeMessage(row));
            return MediaController.getInstance().setPlaylist(playlist, message, 0);
        }
        if (message.isVoice() || message.isRoundVideo()) return MediaController.getInstance().playMessage(message);
        openOriginal(message); return false;
    }

    private void toggleReaction(ChatMessageCell cell, TLRPC.ReactionCount reaction, boolean longPress) {
        MessageObject message = cell.getMessageObject();
        if (message == null) return;
        if (longPress || reaction == null) { showPostMenu(message); return; }
        if (reaction.reaction instanceof TLRPC.TL_reactionPaid) { openOriginal(message); return; }
        sendReaction(message, ReactionsLayoutInBubble.VisibleReaction.fromTL(reaction.reaction), false, true);
    }

    private void sendReaction(MessageObject message, ReactionsLayoutInBubble.VisibleReaction visible, boolean big, boolean addToRecent) {
        if (destroyed || message == null || visible == null) return;
        if (visible.isStar) { openOriginal(message); return; }
        boolean added = message.selectReaction(visible, big, false);
        ArrayList<ReactionsLayoutInBubble.VisibleReaction> chosen = new ArrayList<>(message.getChoosenReactions());
        // This native copy has the server ID; synthetic IDs never reach the RPC.
        getSendMessagesHelper().sendReaction(message, chosen, added ? visible : null, big, addToRecent, this, () -> {
            if (!destroyed) { feed.replaceMessage(message, message); updateRows(); }
        });
        feed.replaceMessage(message, message);
        updateRows();
    }

    private String postSelectionKey(MessageObject message) {
        return message.getDialogId() + ":" + message.getId();
    }

    private boolean canExportPost(MessageObject message) {
        return message != null && message.canForwardMessage()
                && !getMessagesController().isPeerNoForwards(message.getDialogId());
    }

    private void showPostMenu(MessageObject message) {
        // Do not mount a ChatActivity-dependent reactions popup in an AlertDialog.
        // Long press enters native message selection, never a source-chat redirect.
        togglePostSelection(message);
    }

    private void togglePostSelection(MessageObject message) {
        if (message == null || !FeedMessageUtils.isPostRow(message)) return;
        String key = postSelectionKey(message);
        if (selectedPosts.containsKey(key)) selectedPosts.remove(key);
        else if (selectedPosts.size() < 100) selectedPosts.put(key, message);
        updatePostSelection();
    }

    private void clearPostSelection() {
        selectedPosts.clear();
        updatePostSelection();
    }

    private void updatePostSelection() {
        if (selectedCount == null) return;
        boolean selecting = !selectedPosts.isEmpty();
        boolean exportAllowed = selecting;
        boolean hasText = false;
        for (MessageObject message : selectedPosts.values()) {
            exportAllowed &= canExportPost(message);
            hasText |= (message.messageText != null && message.messageText.length() > 0)
                    || (message.caption != null && message.caption.length() > 0);
        }
        selectedCount.setText(LocaleController.formatNumber(selectedPosts.size(), ','));
        copySelectionItem.setVisibility(exportAllowed && hasText ? View.VISIBLE : View.GONE);
        forwardSelectionItem.setVisibility(exportAllowed ? View.VISIBLE : View.GONE);
        forwardSelectionButton.setVisibility(exportAllowed ? View.VISIBLE : View.GONE);
        if (selecting) actionBar.showActionMode(); else actionBar.hideActionMode();
        if (feedHeader != null) feedHeader.setVisibility(selecting ? View.INVISIBLE : View.VISIBLE);
        if (categoryTabsHost != null) categoryTabsHost.setVisibility(selecting ? View.INVISIBLE : View.VISIBLE);
        if (selecting && pageDown != null) pageDown.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_PAGE_DOWN, false, true);
        if (list != null) {
            for (int i = 0; i < list.getChildCount(); i++) {
                View child = list.getChildAt(i);
                if (child instanceof ChatMessageCell) updatePostSelectionCell((ChatMessageCell) child, true);
            }
            list.requestLayout();
        }
    }

    private void updatePostSelectionCell(ChatMessageCell cell, boolean animated) {
        MessageObject message = cell.getMessageObject();
        boolean selected = message != null && selectedPosts.containsKey(postSelectionKey(message));
        cell.setCheckBoxVisible(!selectedPosts.isEmpty(), animated);
        cell.setChecked(selected, selected, animated);
        cell.setDrawSelectionBackground(selected);
        cell.setCheckPressed(!selected, selected);
    }

    private ArrayList<MessageObject> sortedPostSelection() {
        ArrayList<MessageObject> messages = new ArrayList<>(selectedPosts.values());
        Collections.sort(messages, (a, b) -> {
            int date = Integer.compare(a.messageOwner.date, b.messageOwner.date);
            if (date != 0) return date;
            int source = Long.compare(a.getDialogId(), b.getDialogId());
            return source != 0 ? source : Integer.compare(a.getId(), b.getId());
        });
        return messages;
    }

    private void copyPostSelection() {
        StringBuilder text = new StringBuilder();
        for (MessageObject message : sortedPostSelection()) {
            if (!canExportPost(message)) return;
            CharSequence value = message.caption != null ? message.caption : message.messageText;
            if (value == null || value.length() == 0) continue;
            if (text.length() > 0) text.append("\n\n");
            text.append(value);
        }
        if (text.length() > 0) AndroidUtilities.addToClipboard(text.toString());
        clearPostSelection();
    }

    private void forwardPostSelection() {
        if (getParentActivity() == null || selectedPosts.isEmpty()) return;
        ArrayList<MessageObject> messages = sortedPostSelection();
        for (MessageObject message : messages) if (!canExportPost(message)) return;
        // Native share/forward sheet owns destination restrictions and paid-message confirmation.
        showDialog(new ShareAlert(getParentActivity(), messages, null, false, null, false, getResourceProvider()));
    }

    @Override public boolean onBackPressed(boolean invoked) {
        if (!selectedPosts.isEmpty()) {
            if (invoked) clearPostSelection();
            return false;
        }
        return super.onBackPressed(invoked);
    }

    @Override public void didReceivedNotification(int id, int account, Object... args) {
        if (destroyed) return;
        if (id == NotificationCenter.appDidLogout) {
            destroyed = true;
            AndroidUtilities.cancelRunOnUIThread(refreshRunnable);
            rows.clear(); nativeMessages.clear();
            if (adapter != null) adapter.notifyDataSetChanged();
        } else if (id == NotificationCenter.messagePlayingDidStart || id == NotificationCenter.messagePlayingDidReset
                || id == NotificationCenter.messagePlayingPlayStateChanged || id == NotificationCenter.messagePlayingProgressDidChanged) {
            if (list != null) for (int i = 0; i < list.getChildCount(); i++) {
                View child = list.getChildAt(i);
                if (child instanceof ChatMessageCell) {
                    ChatMessageCell cell = (ChatMessageCell) child;
                    cell.updateButtonState(false, false, false);
                    cell.invalidate();
                }
            }
        } else if (id == NotificationCenter.messagesDidLoad) {
            if ((Integer) args[10] != classGuid) return;
            failed = args.length > 16 && Boolean.TRUE.equals(args[16]);
            updateRows();
        } else if (id == NotificationCenter.feedNeedReload) {
            if (Boolean.TRUE.equals(args[0])) { restoreScroll = true; feed.loadInitial(classGuid, loadIndex++); }
            updateRows();
        } else if (id == NotificationCenter.didReceiveNewMessages) {
            if (!Boolean.TRUE.equals(args[2]) && feed.isIncludedChannelPost((Long) args[0])) scheduleRefresh();
        } else if (id == NotificationCenter.replaceMessagesObjects || id == NotificationCenter.didUpdateMessagesViews
                || id == NotificationCenter.didUpdateReactions) {
            // Let the controller update every cached timeline before repainting.
            if (list != null) list.post(this::updateRows);
        } else if (id == NotificationCenter.messagesDeleted) {
            if (Boolean.TRUE.equals(args[2])) return;
            long channel = (Long) args[1];
            if (channel != 0) { feed.deleteMessages(channel > 0 ? -channel : channel, (ArrayList<Integer>) args[0]); updateRows(); }
        } else if (id == NotificationCenter.historyCleared) {
            feed.deleteHistory((Long) args[0], (Integer) args[1]); updateRows();
        }
    }

    private void showMarkAllReadDialog() {
        if (getParentActivity() == null) return;
        showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
            .setTitle(getString(R.string.MarkAllAsRead))
            .setMessage(getString(R.string.FeedMarkAllReadConfirm))
            .setPositiveButton(getString(R.string.MarkAsRead), (dialog, which) -> {
                integration.markAllRead(); updateRows();
            })
            .setNegativeButton(getString(R.string.Cancel), null).create());
    }

    public void openFeedSettings() { presentFragment(new FeedChannelsActivity()); }

    private void applyFilterChange() {
        if (destroyed) return;
        restoreScroll = true;
        feed.applyConfigChange(needsReload -> {
            if (destroyed) return;
            feed.loadInitial(classGuid, loadIndex++);
            updateRows();
        });
    }

    private final class FeedAdapter extends RecyclerListView.SelectionAdapter {
        FeedAdapter() { setHasStableIds(true); }
        @Override public long getItemId(int position) { return position < rows.size() ? rows.get(position).stableId : Long.MIN_VALUE; }
        @Override public boolean isEnabled(RecyclerView.ViewHolder holder) { return holder.getItemViewType() == 1; }
        @Override public int getItemCount() { return rows.size() + 1; }
        @Override public int getItemViewType(int position) { return position >= rows.size() ? 1 : !FeedMessageUtils.isPostRow(rows.get(position)) ? 2 : 0; }
        @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
            if (type == 2) {
                ChatActionCell service = new ChatActionCell(parent.getContext(), false, getResourceProvider());
                service.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(service);
            }
            if (type == 1) {
                TextView footer = new TextView(parent.getContext());
                footer.setGravity(Gravity.CENTER); footer.setTextSize(14);
                footer.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
                footer.setPadding(dp(24), dp(32), dp(24), dp(32));
                footer.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(footer);
            }
            ChatMessageCell cell = new ChatMessageCell(parent.getContext(), currentAccount, false, sharedResources, getResourceProvider());
            cell.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            cell.setDelegate(new ChatMessageCell.ChatMessageCellDelegate() {
                @Override public boolean canPerformActions() { return selectedPosts.isEmpty(); }
                @Override public boolean hasSelectedMessages() { return !selectedPosts.isEmpty(); }
                @Override public boolean canPerformReply() { return selectedPosts.isEmpty(); }
                @Override public int getChatMode() { return ChatActivity.MODE_SEARCH; }
                @Override public void didPressImage(ChatMessageCell c, float x, float y, boolean fullPreview) {
                    if (!selectedPosts.isEmpty()) togglePostSelection(c.getMessageObject()); else openMedia(c.getMessageObject());
                }
                @Override public void didPressOther(ChatMessageCell c, float x, float y) { showPostMenu(c.getMessageObject()); }
                @Override public void didLongPress(ChatMessageCell c, float x, float y) { showPostMenu(c.getMessageObject()); }
                @Override public void didPressSideButton(ChatMessageCell c) { openOriginal(c.getMessageObject()); }
                @Override public void didPressCommentButton(ChatMessageCell c) { openOriginal(c.getMessageObject()); }
                @Override public void didPressChannelAvatar(ChatMessageCell c, TLRPC.Chat chat, int postId, float x, float y, boolean asForward) { openOriginal(c.getMessageObject()); }
                @Override public void didPressUserAvatar(ChatMessageCell c, TLRPC.User user, float x, float y, boolean asForward) { openOriginal(c.getMessageObject()); }
                @Override public void didPressReplyMessage(ChatMessageCell c, int id, float x, float y, boolean longpress) { openOriginal(c.getMessageObject()); }
                @Override public void didPressReaction(ChatMessageCell c, TLRPC.ReactionCount reaction, boolean longpress, float x, float y) { toggleReaction(c, reaction, longpress); }
                @Override public boolean needPlayMessage(ChatMessageCell c, MessageObject message, boolean muted) { return playAudio(message); }
                @Override public void didPressUrl(ChatMessageCell c, CharacterStyle url, boolean longPress) {
                    if (url instanceof URLSpan) Browser.openUrl(getContext(), ((URLSpan) url).getURL()); else openOriginal(c.getMessageObject());
                }
                @Override public void didPressTime(ChatMessageCell c) { openOriginal(c.getMessageObject()); }
                @Override public void didPressVoteButtons(ChatMessageCell c, ArrayList<TLRPC.PollAnswer> buttons, int showCount, int x, int y) { openOriginal(c.getMessageObject()); }
                @Override public void didPressInstantButton(ChatMessageCell c, int type) { openOriginal(c.getMessageObject()); }
                @Override public void didPressShowMore(ChatMessageCell c) { openOriginal(c.getMessageObject()); }
            });
            return new RecyclerListView.Holder(cell);
        }
        @Override public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            if (position >= rows.size()) {
                int text = feed.isLoading() ? R.string.MeeroFeedLoading : failed ? R.string.MeeroFeedFailed : rows.isEmpty() ? R.string.MeeroFeedEmpty : feed.getStore().isEndReached() ? R.string.MeeroFeedEnd : R.string.MeeroFeedMore;
                ((TextView) holder.itemView).setText(getString(text));
                return;
            }
            if (!FeedMessageUtils.isPostRow(rows.get(position))) {
                MessageObject service = rows.get(position);
                ((ChatActionCell) holder.itemView).setCustomText(service.type == MessageObject.TYPE_LOADING
                        ? getString(R.string.UnreadMessages) : service.messageText); return;
            }
            ChatMessageCell cell = (ChatMessageCell) holder.itemView;
            MessageObject message = nativeMessage(rows.get(position));
            long chatId = -message.getDialogId();
            if (getMessagesController().getChatFull(chatId) == null && requestedChatInfo.add(chatId)) {
                getMessagesController().loadFullChat(chatId, classGuid, false);
            }
            cell.isChat = true;
            cell.setMessageObject(message, null, false, false, true, false);
            updatePostSelectionCell(cell, false);
        }
    }
}
