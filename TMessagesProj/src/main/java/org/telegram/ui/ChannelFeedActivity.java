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
import com.exteragram.messenger.feed.FeedMessageUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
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
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ReactionsContainerLayout;
import org.telegram.ui.Components.Reactions.ReactionsLayoutInBubble;

/**
 * An isolated host for the upstream multi-channel feed engine. Native cells and
 * actions always receive a separate real-ID message. Synthetic feed IDs are only
 * RecyclerView identities and are never submitted to Telegram APIs.
 */
public class ChannelFeedActivity extends BaseFragment implements MainTabsActivity.TabFragmentDelegate, NotificationCenter.NotificationCenterDelegate {
    private FeedController feed;
    private RecyclerListView list;
    private LinearLayoutManager layout;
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
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(getString(R.string.MeeroChannelFeed));
        actionBar.setAllowOverlayTitle(true);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) finishFragment();
                else if (id == 1) openFeedSettings();
                else if (id == 2) showCategories();
            }
        });
        actionBar.createMenu().addItem(2, R.drawable.msg_channel).setContentDescription(getString(R.string.MeeroFeedCategories));
        actionBar.createMenu().addItem(1, R.drawable.msg_settings).setContentDescription(getString(R.string.MeeroFeedSettings));
        FrameLayout root = new FrameLayout(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                if (list != null) {
                    int top = ActionBar.getCurrentActionBarHeight() + (actionBar.getOccupyStatusBar() ? AndroidUtilities.statusBarHeight : 0);
                    list.setPadding(0, top + dp(6), 0, Math.max(dp(92), bottomInset + dp(72)) + playerInset);
                }
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        sharedResources = new ChatMessageSharedResources(context);
        fragmentView = root;
        root.setBackgroundColor(getThemedColor(Theme.key_chat_wallpaper));
        list = new RecyclerListView(context, getResourceProvider());
        list.setClipToPadding(false);
        list.setPadding(0, dp(6), 0, dp(92)); // Capsule/mini-player clearance; tab count is unchanged.
        layout = new LinearLayoutManager(context);
        list.setLayoutManager(layout);
        list.setItemAnimator(null);
        restoreScroll = true;
        adapter = new FeedAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((view, position) -> {
            if (position < rows.size() || feed.isLoading()) return;
            failed = false;
            if (rows.isEmpty()) { feed.loadInitial(classGuid, loadIndex++); updateRows(); }
            else loadOlder();
        });
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy > 0 && layout.findLastVisibleItemPosition() >= rows.size() - 5) list.post(ChannelFeedActivity.this::loadOlder);
                if (resumed) markVisibleRead();
            }
            @Override public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int state) {
                if (state == RecyclerView.SCROLL_STATE_IDLE && resumed) markVisibleRead();
            }
        });
        root.addView(list, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        if (!active) { feed.setUiActive(true); active = true; }
        updateRows();
        feed.loadInitial(classGuid, loadIndex++);
        updateRows();
        return root;
    }

    @Override public void onResume() {
        super.onResume();
        if (!resumed) { resumed = true; feed.setUiResumed(true); }
        feed.refreshReadState(() -> { if (!destroyed) updateRows(); });
        updateRows();
        scheduleRefresh();
    }

    @Override public void onPause() {
        saveScroll();
        if (resumed) { resumed = false; feed.setUiResumed(false); }
        AndroidUtilities.cancelRunOnUIThread(refreshRunnable);
        refreshPending = false;
        super.onPause();
    }

    @Override public void onFragmentDestroy() {
        destroyed = true;
        saveScroll();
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
        if (destroyed || adapter == null) return;
        if (list.isComputingLayout()) { list.post(this::updateRows); return; }
        rows.clear();
        rows.addAll(feed.getStore().getVisibleMessages());
        nativeMessages.clear();
        adapter.notifyDataSetChanged();
        FeedConfig.Category category = FeedConfig.getInstance(currentAccount).getSelectedCategory();
        actionBar.setTitle(category == null ? getString(R.string.MeeroChannelFeed) : category.getTitle());
        actionBar.setSubtitle(feed.getUnreadCount() > 0 ? getString(R.string.MeeroFeedUnread) + ": " + feed.getUnreadCount() : null);
        if (restoreScroll && !rows.isEmpty()) {
            restoreScroll = false;
            FeedController.SavedScrollPosition saved = feed.getSavedScrollPosition();
            if (saved != null) {
                for (int i = 0; i < rows.size(); i++) {
                    MessageObject m = rows.get(i);
                    if (m.getDialogId() == saved.dialogId && m.getRealId() == saved.messageId) {
                        layout.scrollToPositionWithOffset(i, saved.offsetTop); break;
                    }
                }
            }
        }
    }

    private void saveScroll() {
        if (layout == null || feed == null) return;
        int index = layout.findFirstVisibleItemPosition();
        if (index < 0 || index >= rows.size()) return;
        MessageObject m = rows.get(index);
        View child = layout.findViewByPosition(index);
        feed.saveScrollPosition(feed.getActiveTimelineId(), m.getDialogId(), m.getRealId(), child == null ? 0 : child.getTop() - list.getPaddingTop());
    }

    private void markVisibleRead() {
        // Never mark a prefetched/off-screen row read.
        if (!resumed || list == null || !list.isShown()) return;
        int first = Math.max(0, layout.findFirstVisibleItemPosition());
        int last = Math.min(rows.size() - 1, layout.findLastVisibleItemPosition());
        for (int i = first; i <= last; i++) {
            View child = layout.findViewByPosition(i);
            if (child != null && child.getBottom() > list.getPaddingTop() && child.getTop() < list.getHeight() - list.getPaddingBottom()) feed.onPostSeen(rows.get(i));
        }
    }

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
            for (MessageObject row : rows) if (row.getDialogId() == message.getDialogId() && row.isMusic()) playlist.add(nativeMessage(row));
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

    private void showPostMenu(MessageObject message) {
        if (getParentActivity() == null || message == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.MeeroChannelFeed))
                .setPositiveButton(getString(R.string.MeeroFeedOpenPost), (dialog, which) -> openOriginal(message))
                .setNegativeButton(getString(R.string.Cancel), null);
        TLRPC.ChatFull info = getMessagesController().getChatFull(-message.getDialogId());
        if (info == null) {
            getMessagesController().loadFullChat(-message.getDialogId(), classGuid, false);
            showDialog(builder.create());
            return;
        }
        ReactionsContainerLayout picker = new ReactionsContainerLayout(ReactionsContainerLayout.TYPE_DEFAULT,
                this, getParentActivity(), currentAccount, getResourceProvider());
        picker.forceAttachToParent = true;
        picker.skipEnterAnimation = true;
        final AlertDialog[] dialog = new AlertDialog[1];
        picker.setDelegate(new ReactionsContainerLayout.ReactionsContainerDelegate() {
            @Override public void onReactionClicked(View view, ReactionsLayoutInBubble.VisibleReaction visible, boolean longpress, boolean addToRecent) {
                if (picker.getReactionsWindow() != null) picker.getReactionsWindow().dismiss(false);
                if (dialog[0] != null) dialog[0].dismiss();
                sendReaction(message, visible, longpress, addToRecent);
            }
            @Override public void hideMenu() { if (dialog[0] != null) dialog[0].dismiss(); }
        });
        picker.setMessage(message, info, false);
        picker.setTransitionProgress(1);
        dialog[0] = builder.setView(picker, dp(80)).create();
        showDialog(dialog[0]);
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

    public void openFeedSettings() {
        if (getParentActivity() == null) return;
        FeedConfig config = FeedConfig.getInstance(currentAccount);
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(getString(R.string.MeeroFeedSettings))
                .setItems(new CharSequence[]{getString(R.string.MeeroFeedRefresh), getString(R.string.MeeroFeedChannels),
                        (config.isIncludeArchived() ? "✓ " : "") + getString(R.string.MeeroFeedArchived),
                        getString(R.string.MeeroFeedCategories), getString(R.string.MeeroFeedManageCategories), getString(R.string.MeeroFeedMarkRead)}, (dialog, which) -> {
                    if (which == 0) { failed = false; scheduleRefresh(); }
                    else if (which == 1) chooseChannels(null, null);
                    else if (which == 2) { config.setIncludeArchived(!config.isIncludeArchived()); applyFilterChange(); }
                    else if (which == 3) showCategories();
                    else if (which == 4) manageCategories();
                    else { feed.markAllRead(); updateRows(); }
                }).setNegativeButton(getString(R.string.Cancel), null).create());
    }

    private void applyFilterChange() {
        if (destroyed) return;
        restoreScroll = true;
        feed.applyConfigChange(needsReload -> {
            if (destroyed) return;
            feed.loadInitial(classGuid, loadIndex++);
            updateRows();
        });
    }

    private void showCategories() {
        if (getParentActivity() == null) return;
        List<FeedConfig.Category> categories = FeedConfig.getInstance(currentAccount).getVisibleCategories();
        CharSequence[] names = new CharSequence[categories.size() + 2];
        names[0] = getString(R.string.MeeroFeedAll);
        for (int i = 0; i < categories.size(); i++) names[i + 1] = categories.get(i).getTitle();
        names[names.length - 1] = getString(R.string.MeeroFeedNewCategory);
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(getString(R.string.MeeroFeedCategories))
                .setItems(names, (dialog, which) -> {
                    if (which == names.length - 1) { editCategory(null); return; }
                    saveScroll();
                    if (feed.selectCategory(which == 0 ? 0 : categories.get(which - 1).getId())) {
                        feed.activateSelectedTimeline();
                        restoreScroll = true; feed.loadInitial(classGuid, loadIndex++); updateRows();
                    }
                }).setNegativeButton(getString(R.string.Cancel), null).create());
    }

    private void manageCategories() {
        if (getParentActivity() == null) return;
        List<FeedConfig.Category> categories = FeedConfig.getInstance(currentAccount).getCategories();
        if (categories.isEmpty()) { editCategory(null); return; }
        CharSequence[] names = new CharSequence[categories.size()];
        for (int i = 0; i < names.length; i++) names[i] = categories.get(i).getTitle();
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(getString(R.string.MeeroFeedManageCategories))
                .setItems(names, (dialog, which) -> {
                    FeedConfig.Category category = categories.get(which);
                    showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(category.getTitle())
                            .setItems(new CharSequence[]{getString(R.string.MeeroFeedEditCategory), getString(R.string.MeeroFeedDeleteCategory)}, (d, action) -> {
                                if (action == 0) editCategory(category);
                                else {
                                    showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(getString(R.string.MeeroFeedDeleteCategory))
                                            .setMessage(category.getTitle()).setPositiveButton(getString(R.string.Delete), (confirm, button) -> {
                                                FeedConfig.getInstance(currentAccount).deleteCategory(category.getId());
                                                feed.activateSelectedTimeline(); applyFilterChange();
                                            }).setNegativeButton(getString(R.string.Cancel), null).create());
                                }
                            }).setNegativeButton(getString(R.string.Cancel), null).create());
                }).setNegativeButton(getString(R.string.Cancel), null).create());
    }

    private void editCategory(FeedConfig.Category category) {
        if (getParentActivity() == null) return;
        EditTextBoldCursor input = new EditTextBoldCursor(getParentActivity());
        input.setTextSize(18); input.setSingleLine(true);
        input.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
        input.setHintTextColor(getThemedColor(Theme.key_dialogTextHint));
        input.setHint(getString(R.string.MeeroFeedCategoryName));
        input.setPadding(dp(24), dp(12), dp(24), dp(12));
        if (category != null) input.setText(category.getTitle());
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(getString(category == null ? R.string.MeeroFeedNewCategory : R.string.MeeroFeedEditCategory))
                .setView(input).setPositiveButton(getString(R.string.Next), (dialog, which) -> {
                    String title = input.getText().toString().trim();
                    if (!title.isEmpty()) chooseChannels(category, title);
                }).setNegativeButton(getString(R.string.Cancel), null).create());
    }

    private void chooseChannels(FeedConfig.Category category, String title) {
        if (getParentActivity() == null) return;
        feed.loadChannels(true, (channels, includedCount, loadFailed, snapshot) -> {
            if (destroyed || getParentActivity() == null) return;
            if (loadFailed) {
                showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(getString(R.string.MeeroFeedChannels))
                        .setMessage(getString(R.string.MeeroFeedFailed)).setPositiveButton(getString(R.string.OK), null).create());
                return;
            }
            FeedConfig config = FeedConfig.getInstance(currentAccount);
            HashSet<Long> selected = new HashSet<>();
            for (TLRPC.Chat channel : channels) {
                long did = -channel.id;
                if (title == null ? !config.isExcluded(did) : category != null && category.getChannels().contains(did)) selected.add(did);
            }
            RecyclerListView chooser = new RecyclerListView(getParentActivity(), getResourceProvider());
            chooser.setLayoutManager(new LinearLayoutManager(getParentActivity()));
            chooser.setAdapter(new RecyclerListView.SelectionAdapter() {
                @Override public boolean isEnabled(RecyclerView.ViewHolder holder) { return true; }
                @Override public int getItemCount() { return channels.size(); }
                @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
                    TextCheckCell cell = new TextCheckCell(parent.getContext());
                    cell.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    return new RecyclerListView.Holder(cell);
                }
                @Override public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
                    TLRPC.Chat chat = channels.get(position);
                    ((TextCheckCell) holder.itemView).setTextAndCheck(chat.title, selected.contains(-chat.id), position < channels.size() - 1);
                }
            });
            chooser.setOnItemClickListener((view, position) -> {
                long did = -channels.get(position).id;
                if (!selected.remove(did)) selected.add(did);
                ((TextCheckCell) view).setChecked(selected.contains(did));
            });
            if (channels.isEmpty()) {
                showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(getString(R.string.MeeroFeedChannels))
                        .setMessage(getString(R.string.MeeroFeedEmpty)).setPositiveButton(getString(R.string.OK), null).create());
                return;
            }
            showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(title == null ? getString(R.string.MeeroFeedChannels) : title)
                    .setView(chooser, dp(360)).setPositiveButton(getString(R.string.Save), (dialog, which) -> {
                        if (title == null) {
                            for (TLRPC.Chat channel : channels) config.setExcluded(-channel.id, !selected.contains(-channel.id));
                        } else {
                            config.saveCategory(category == null ? 0 : category.getId(), title, category == null ? 0 : category.getEmojiId(), selected);
                            feed.notifyCategoriesChanged();
                        }
                        applyFilterChange();
                    }).setNegativeButton(getString(R.string.Cancel), null).create());
        });
    }

    private final class FeedAdapter extends RecyclerListView.SelectionAdapter {
        @Override public boolean isEnabled(RecyclerView.ViewHolder holder) { return holder.getItemViewType() == 1; }
        @Override public int getItemCount() { return rows.size() + 1; }
        @Override public int getItemViewType(int position) { return position < rows.size() ? 0 : 1; }
        @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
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
                @Override public boolean canPerformActions() { return true; }
                @Override public int getChatMode() { return ChatActivity.MODE_SEARCH; }
                @Override public void didPressImage(ChatMessageCell c, float x, float y, boolean fullPreview) { openMedia(c.getMessageObject()); }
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
            ChatMessageCell cell = (ChatMessageCell) holder.itemView;
            MessageObject message = nativeMessage(rows.get(position));
            long chatId = -message.getDialogId();
            if (getMessagesController().getChatFull(chatId) == null && requestedChatInfo.add(chatId)) {
                getMessagesController().loadFullChat(chatId, classGuid, false);
            }
            cell.isChat = true;
            cell.setMessageObject(message, null, false, false, true, false);
            cell.setCheckPressed(true, false);
        }
    }
}
