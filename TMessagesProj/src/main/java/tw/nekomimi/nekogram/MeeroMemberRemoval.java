package tw.nekomimi.nekogram;

import java.util.ArrayList;
import java.util.HashSet;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

/** Explicit, single-run account-admin operation. All state is confined to the UI thread.
 * Snapshot before mutation avoids pagination skips. No background restart or rate-limit retry.
 */
public final class MeeroMemberRemoval {
    private static final MeeroMemberRemoval[] active = new MeeroMemberRemoval[UserConfig.MAX_ACCOUNT_COUNT];
    private static final String[] last = new String[UserConfig.MAX_ACCOUNT_COUNT];
    public final long chatId;
    public final boolean channel;
    private final int account;
    private final long owner;
    private final boolean ban;
    private final int memberDelayMs;
    private boolean running = true, stopRequested;
    private final ArrayList<Long> members = new ArrayList<>();
    private final HashSet<Long> seen = new HashSet<>();
    private int offset, index;
    private String status;

    private MeeroMemberRemoval(int account, TLRPC.Chat chat, boolean ban, boolean instant) {
        this.account = account; this.chatId = chat.id; this.ban = ban;
        memberDelayMs = instant ? 0 : 1500;
        this.channel = ChatObject.isChannelAndNotMegaGroup(chat);
        owner = UserConfig.getInstance(account).getClientUserId();
        status = text(R.string.MeeroPurgeCollecting);
    }
    private static String text(int id) { return LocaleController.getString(id); }
    public boolean isStopping() { return stopRequested; }
    public static MeeroMemberRemoval get(int account) { return active[account]; }
    public static String status(int account) {
        return active[account] != null ? active[account].status : last[account] != null ? last[account] : text(R.string.MeeroPurgeIdle);
    }
    public static boolean eligible(TLRPC.Chat chat, boolean channel) {
        return chat != null && !chat.left && !chat.kicked && chat.migrated_to == null
                && ChatObject.isChannelAndNotMegaGroup(chat) == channel
                && !chat.gigagroup && ChatObject.canBlockUsers(chat);
    }
    public static String start(int account, long chatId, boolean channel, boolean ban) {
        return start(account, chatId, channel, ban, false);
    }
    public static String start(int account, long chatId, boolean channel, boolean ban, boolean instant) {
        if (active[account] != null) return text(R.string.MeeroPurgeBusy);
        TLRPC.Chat chat = MessagesController.getInstance(account).getChat(chatId);
        if (!UserConfig.getInstance(account).isClientActivated() || !eligible(chat, channel)) return text(R.string.MeeroPurgePermission);
        if (ban && !ChatObject.isChannel(chat)) return text(R.string.MeeroPurgeLegacy);
        MeeroMemberRemoval task = new MeeroMemberRemoval(account, chat, ban, instant);
        active[account] = task;
        task.collect();
        return null;
    }
    public static void stop(int account) {
        MeeroMemberRemoval task = active[account];
        if (task != null) {
            // Let an already-sent ban complete its unban for kick mode.
            task.stopRequested = true;
            task.status = text(R.string.MeeroPurgeStopped).replace("%1$d", Integer.toString(task.index));
        }
    }
    private boolean valid() {
        return UserConfig.getInstance(account).isClientActivated()
                && UserConfig.getInstance(account).getClientUserId() == owner
                && eligible(MessagesController.getInstance(account).getChat(chatId), channel);
    }
    private void finish(String value) {
        running = false; status = value; last[account] = value;
        if (active[account] == this) active[account] = null;
    }
    private boolean canContinue() {
        if (!running) return false;
        if (!valid()) { finish(text(R.string.MeeroPurgePermission)); return false; }
        if (stopRequested) { finish(text(R.string.MeeroPurgeStopped).replace("%1$d", Integer.toString(index))); return false; }
        return true;
    }
    private void error(String error) { finish(text(R.string.MeeroPurgeError).replace("%1$s", error == null ? "UNKNOWN" : error)); }
    private void collect() {
        if (!canContinue()) return;
        MessagesController mc = MessagesController.getInstance(account);
        if (!ChatObject.isChannel(mc.getChat(chatId))) {
            TLRPC.TL_messages_getFullChat req = new TLRPC.TL_messages_getFullChat(); req.chat_id = chatId;
            ConnectionsManager.getInstance(account).sendRequest(req, (response, err) -> AndroidUtilities.runOnUIThread(() -> {
                if (!canContinue()) return;
                if (err != null) { error(err.text); return; }
                if (!(response instanceof TLRPC.TL_messages_chatFull)) { error("UNEXPECTED_RESPONSE"); return; }
                TLRPC.TL_messages_chatFull data = (TLRPC.TL_messages_chatFull) response;
                mc.putUsers(data.users, false); mc.putChats(data.chats, false);
                if (data.full_chat.participants == null) { error("PARTICIPANTS_UNAVAILABLE"); return; }
                for (TLRPC.ChatParticipant p : data.full_chat.participants.participants) {
                    if (p instanceof TLRPC.TL_chatParticipant && p.user_id != owner && seen.add(p.user_id)) members.add(p.user_id);
                }
                next();
            }));
            return;
        }
        TLRPC.TL_channels_getParticipants req = new TLRPC.TL_channels_getParticipants();
        req.channel = mc.getInputChannel(chatId); req.filter = new TLRPC.TL_channelParticipantsRecent();
        req.offset = offset; req.limit = 100;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (!canContinue()) return;
            if (err != null) { error(err.text); return; }
            if (!(response instanceof TLRPC.TL_channels_channelParticipants)) { error("PARTICIPANTS_UNAVAILABLE"); return; }
            TLRPC.TL_channels_channelParticipants data = (TLRPC.TL_channels_channelParticipants) response;
            mc.putUsers(data.users, false); mc.putChats(data.chats, false);
            int before = seen.size();
            for (TLRPC.ChannelParticipant p : data.participants) {
                long id = p.peer == null ? 0 : p.peer.user_id;
                if (p instanceof TLRPC.TL_channelParticipant && id != owner && id > 0 && seen.add(id)) members.add(id);
            }
            offset += data.participants.size();
            if (data.participants.size() < 100 || offset >= data.count || seen.size() == before) next();
            else AndroidUtilities.runOnUIThread(this::collect, 1000);
        }));
    }
    private void next() {
        if (!canContinue()) return;
        if (index >= members.size()) { finish(text(R.string.MeeroPurgeDone).replace("%1$d", Integer.toString(index))); return; }
        status = text(R.string.MeeroPurgeProgress).replace("%1$d", Integer.toString(index)).replace("%2$d", Integer.toString(members.size()));
        long id = members.get(index);
        MessagesController mc = MessagesController.getInstance(account);
        if (mc.getUser(id) == null) { error("USER_UNAVAILABLE"); return; }
        TLObject req;
        if (ChatObject.isChannel(mc.getChat(chatId))) req = restriction(id, true);
        else {
            TLRPC.TL_messages_deleteChatUser remove = new TLRPC.TL_messages_deleteChatUser();
            remove.chat_id = chatId; remove.user_id = mc.getInputUser(mc.getUser(id)); req = remove;
        }
        ConnectionsManager.getInstance(account).sendRequest(req, (response, err) -> {
            if (response instanceof TLRPC.Updates) mc.processUpdates((TLRPC.Updates) response, false);
            AndroidUtilities.runOnUIThread(() -> {
                if (!running) return;
                if (err != null) { error(err.text); return; }
                if (!ban && ChatObject.isChannel(mc.getChat(chatId))) {
                    // Mandatory cleanup of this successful removal even if Stop was tapped.
                    if (!valid()) { error("UNBAN_NOT_COMPLETED"); return; }
                    ConnectionsManager.getInstance(account).sendRequest(restriction(id, false), (unbanResponse, unbanError) -> {
                        if (unbanResponse instanceof TLRPC.Updates) mc.processUpdates((TLRPC.Updates) unbanResponse, false);
                        AndroidUtilities.runOnUIThread(() -> {
                            if (unbanError != null) { error("UNBAN_NOT_COMPLETED: " + unbanError.text); return; }
                            completed();
                        });
                    });
                } else completed();
            });
        });
    }
    private TLRPC.TL_channels_editBanned restriction(long id, boolean blocked) {
        MessagesController mc = MessagesController.getInstance(account);
        TLRPC.TL_channels_editBanned req = new TLRPC.TL_channels_editBanned();
        req.channel = mc.getInputChannel(chatId); req.participant = mc.getInputPeer(id);
        req.banned_rights = new TLRPC.TL_chatBannedRights();
        req.banned_rights.view_messages = blocked;
        return req;
    }
    private void completed() { index++; AndroidUtilities.runOnUIThread(this::next, memberDelayMs); }
}
