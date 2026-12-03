package tw.nekomimi.nekogram.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.HashSet;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import tw.nekomimi.nekogram.MeeroMemberRemoval;

/** Member removal is explicitly confirmed, never restored as an enabled preference. */
public class MeeroMemberRemovalActivity extends BaseNekoSettingsActivity {
    private final int page; // 0 hub, 1 channels, 2 groups
    private int enableRow, targetRow, methodRow, timingRow, statusRow, noteRow;
    private boolean resumed;
    // Keep the user's switch state until explicitly disabled, even if a
    // single run completes. Never persist/restart a destructive operation.
    private Boolean enabledForPage;
    private boolean sectionEnabled() {
        MeeroMemberRemoval task = MeeroMemberRemoval.get(currentAccount);
        return enabledForPage != null ? enabledForPage
                : task != null && task.channel == channel() && !task.isStopping();
    }
    public MeeroMemberRemovalActivity() { this(0); }
    private MeeroMemberRemovalActivity(int page) { this.page = page; }
    private boolean channel() { return page == 1; }
    private String key() { return "meero_member_removal_" + page; }
    private SharedPreferences prefs() { return MessagesController.getMainSettings(currentAccount); }
    private long target() { return prefs().getLong(key() + "_target", 0); }
    private boolean ban() { return prefs().getBoolean(key() + "_ban", false); }
    private boolean instant() { return prefs().getBoolean(key() + "_instant", false); }
    private String timing(boolean instant) { return tr(instant ? R.string.MeeroPurgeInstant : R.string.MeeroPurgeWait); }
    private String tr(int id) { return LocaleController.getString(id); }
    private String method(boolean ban) { return tr(ban ? R.string.MeeroPurgeBan : R.string.MeeroPurgeKick); }
    private String targetName() {
        TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(target());
        return chat == null ? tr(R.string.MeeroPurgeNone) : chat.title;
    }
    @Override protected String getActionBarTitle() { return tr(page == 0 ? R.string.MeeroPurgeTitle : channel() ? R.string.MeeroPurgeChannels : R.string.MeeroPurgeGroups); }
    @Override protected boolean meeroGlassScreen() { return true; }
    @Override protected BaseListAdapter createAdapter(Context c) { return new Adapter(c); }
    @Override protected void updateRows() {
        super.updateRows();
        if (page == 0) { addRow(); addRow(); return; }
        enableRow = addRow(); targetRow = addRow(); methodRow = addRow(); timingRow = addRow(); statusRow = addRow(); noteRow = addRow();
    }
    private void refresh() { if (listAdapter != null) listAdapter.notifyDataSetChanged(); }
    private final Runnable ticker = new Runnable() {
        @Override public void run() { if (!resumed) return; refresh(); AndroidUtilities.runOnUIThread(this, 1000); }
    };
    @Override public void onResume() { super.onResume(); resumed = true; refresh(); AndroidUtilities.cancelRunOnUIThread(ticker); AndroidUtilities.runOnUIThread(ticker, 1000); }
    @Override public void onPause() { resumed = false; AndroidUtilities.cancelRunOnUIThread(ticker); super.onPause(); }
    private void alert(String message) {
        if (getParentActivity() != null) showDialog(new AlertDialog.Builder(getParentActivity()).setMessage(message).setPositiveButton(tr(R.string.OK), null).create());
    }
    @Override protected void onItemClick(View view, int p, float x, float y) {
        if (page == 0) { presentFragment(new MeeroMemberRemovalActivity(p == 0 ? 1 : 2)); return; }
        MeeroMemberRemoval task = MeeroMemberRemoval.get(currentAccount);
        if (p == enableRow) {
            if (sectionEnabled()) {
                enabledForPage = false;
                if (task != null && task.channel == channel()) MeeroMemberRemoval.stop(currentAccount);
                refresh(); return;
            }
            if (task != null) {
                if (task.channel == channel()) MeeroMemberRemoval.stop(currentAccount);
                else alert(tr(R.string.MeeroPurgeBusy));
                refresh(); return;
            }
            final long chosen = target(); final boolean chosenBan = ban(); final boolean chosenInstant = instant();
            if (chosen == 0) { alert(tr(channel() ? R.string.MeeroPurgeMissingChannel : R.string.MeeroPurgeMissingGroup)); refresh(); return; }
            TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(chosen);
            if (!MeeroMemberRemoval.eligible(chat, channel())) { alert(tr(R.string.MeeroPurgePermission)); return; }
            if (chosenBan && !org.telegram.messenger.ChatObject.isChannel(chat)) { alert(tr(R.string.MeeroPurgeLegacy)); return; }
            String warning = tr(R.string.MeeroPurgeWarning).replace("%1$s", chat.title).replace("%2$s", method(chosenBan))
                    + "\n" + tr(R.string.MeeroPurgeTiming) + ": " + timing(chosenInstant);
            showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(getActionBarTitle()).setMessage(warning)
                .setPositiveButton(tr(R.string.MeeroPurgeAgree), (d, w) -> {
                    String error = MeeroMemberRemoval.start(currentAccount, chosen, channel(), chosenBan, chosenInstant);
                    enabledForPage = error == null;
                    if (error != null) alert(error);
                    refresh();
                }).setNegativeButton(tr(R.string.Cancel), (d, w) -> refresh()).create());
        } else if (p == targetRow || p == methodRow || p == timingRow) {
            if (p == targetRow) { targetOptions(); return; }
            if (task != null) { alert(tr(R.string.MeeroPurgeBusy)); return; }
            if (p == targetRow) chooseTarget();
            else if (p == timingRow) showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(tr(R.string.MeeroPurgeTiming)).setIosChoiceSheet()
                .setItems(new CharSequence[]{timing(true), timing(false)}, (d, which) -> {
                    prefs().edit().putBoolean(key() + "_instant", which == 0).apply(); refresh();
                }).create());
            else showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(tr(R.string.MeeroPurgeMode)).setIosChoiceSheet()
                .setItems(new CharSequence[]{method(false), method(true)}, (d, which) -> {
                    prefs().edit().putBoolean(key() + "_ban", which == 1).apply(); refresh();
                }).create());
        }
    }
    private void targetOptions() {
        if (target() == 0) { chooseTarget(); return; }
        final long selected = target();
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(targetName()).setIosChoiceSheet()
            .setItems(new CharSequence[]{tr(channel() ? R.string.MeeroPurgeChooseChannel : R.string.MeeroPurgeChooseGroup), tr(R.string.Delete)}, (d, which) -> {
                if (which == 0) {
                    if (MeeroMemberRemoval.get(currentAccount) != null) { alert(tr(R.string.MeeroPurgeBusy)); return; }
                    chooseTarget();
                } else if (target() == selected) {
                    MeeroMemberRemoval task = MeeroMemberRemoval.get(currentAccount);
                    if (task != null && task.channel == channel()) MeeroMemberRemoval.stop(currentAccount);
                    enabledForPage = false;
                    prefs().edit().remove(key() + "_target").apply();
                    refresh();
                }
            }).create());
    }
    private void chooseTarget() {
        if (MeeroMemberRemoval.get(currentAccount) != null) { alert(tr(R.string.MeeroPurgeBusy)); return; }
        ArrayList<TLRPC.Chat> chats = new ArrayList<>();
        HashSet<Long> seen = new HashSet<>();
        MessagesController mc = MessagesController.getInstance(currentAccount);
        for (TLRPC.Dialog dialog : new ArrayList<>(mc.getAllDialogs())) {
            if (dialog.id >= 0) continue;
            TLRPC.Chat chat = mc.getChat(-dialog.id);
            if (MeeroMemberRemoval.eligible(chat, channel()) && seen.add(chat.id)) chats.add(chat);
        }
        if (chats.isEmpty()) { alert(tr(R.string.MeeroPurgeNoTargets)); return; }
        chats.sort((a, b) -> a.title.compareToIgnoreCase(b.title));
        CharSequence[] names = new CharSequence[chats.size()];
        for (int i = 0; i < names.length; i++) names[i] = chats.get(i).title;
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(tr(channel() ? R.string.MeeroPurgeChooseChannel : R.string.MeeroPurgeChooseGroup))
            .setItems(names, (d, which) -> { prefs().edit().putLong(key() + "_target", chats.get(which).id).apply(); enabledForPage = false; refresh(); }).create());
    }
    private class Adapter extends BaseListAdapter {
        Adapter(Context c) { super(c); }
        @Override public int getItemViewType(int p) { return page != 0 && p == enableRow ? TYPE_CHECK : page != 0 && p == noteRow ? TYPE_INFO_PRIVACY : TYPE_TEXT; }
        @Override public boolean isEnabled(RecyclerView.ViewHolder h) { int p = h.getAdapterPosition(); return page == 0 || p == enableRow || p == targetRow || p == methodRow || p == timingRow; }
        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int p, boolean partial) {
            if (page == 0) { ((TextCell) h.itemView).setTextAndValue(tr(p == 0 ? R.string.MeeroPurgeChannels : R.string.MeeroPurgeGroups), "", p == 0); return; }
            if (p == enableRow) {
                MeeroMemberRemoval task = MeeroMemberRemoval.get(currentAccount);
                ((TextCheckCell) h.itemView).setTextAndCheck(tr(R.string.MeeroPurgeEnable), sectionEnabled(), true); return;
            }
            if (p == noteRow) { ((TextInfoPrivacyCell) h.itemView).setText(tr(R.string.MeeroPurgeNote) + "\n\n" + tr(R.string.MeeroPurgeTimingNote)); return; }
            TextCell cell = (TextCell) h.itemView;
            if (p == targetRow) cell.setTextAndValue(tr(channel() ? R.string.MeeroPurgeChooseChannel : R.string.MeeroPurgeChooseGroup), targetName(), true);
            else if (p == methodRow) cell.setTextAndValue(tr(R.string.MeeroPurgeMode), method(ban()), true);
            else if (p == timingRow) cell.setTextAndValue(tr(R.string.MeeroPurgeTiming), timing(instant()), true);
            else if (p == statusRow) cell.setTextAndValue(tr(R.string.MeeroPurgeStatus), MeeroMemberRemoval.status(currentAccount), false);
        }
    }
}
