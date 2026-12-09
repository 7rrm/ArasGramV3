/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.feed;

import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import java.util.Calendar;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ChatActivity;

/** Modified integration: synthetic IDs stay in FeedStore, never reach native API actions. */
public final class FeedMessageUtils {
    private FeedMessageUtils() {}
    public static boolean isPostRow(MessageObject row) {
        return row != null && !row.isDateObject && row.type != MessageObject.TYPE_LOADING && !row.isSponsored();
    }

    public static TLRPC.Chat resolveDisplayChannel(MessageObject messageObject) {
        if (messageObject == null
                || messageObject.messageOwner == null
                || messageObject.searchType != ChatActivity.SEARCH_FEED
                || messageObject.preview
                || messageObject.isSponsored()
                || messageObject.type == MessageObject.TYPE_JOINED_CHANNEL
                || !messageObject.messageOwner.post
                || messageObject.messageOwner.action != null
                || messageObject.messageOwner.peer_id == null
                || messageObject.messageOwner.peer_id.channel_id == 0) {
            return null;
        }
        TLRPC.Chat channel = MessagesController.getInstance(messageObject.currentAccount)
                .getChat(messageObject.messageOwner.peer_id.channel_id);
        return ChatObject.isChannelAndNotMegaGroup(channel) ? channel : null;
    }

    public static boolean hasProfileSignature(MessageObject messageObject) {
        TLRPC.Chat channel = resolveDisplayChannel(messageObject);
        return channel != null && channel.signature_profiles;
    }

    public static boolean shouldMergePosts(
            MessageObject upper,
            TLRPC.Chat upperChannel,
            MessageObject lower,
            TLRPC.Chat lowerChannel
    ) {
        return upperChannel != null
                && lowerChannel != null
                && upperChannel.id == lowerChannel.id
                && upper.contentType == lower.contentType
                && !(upper.messageOwner.reply_markup instanceof TLRPC.TL_replyInlineMarkup)
                && upper.isOutOwner() == lower.isOutOwner()
                && Math.abs(upper.messageOwner.date - lower.messageOwner.date) <= 5 * 60
                && lower.messageOwner.paid_message_stars <= 0
                && DialogObject.getPeerDialogId(upper.messageOwner.guestchat_via_from)
                    == DialogObject.getPeerDialogId(lower.messageOwner.guestchat_via_from);
    }

    public static MessageObject createUnreadDivider(int currentAccount, int stableId) {
        TLRPC.Message dateMsg = new TLRPC.TL_message();
        dateMsg.message = "";
        dateMsg.id = 0;
        MessageObject dateObj = new MessageObject(currentAccount, dateMsg, false, false);
        dateObj.type = MessageObject.TYPE_LOADING;
        dateObj.contentType = 2;
        dateObj.stableId = stableId;
        return dateObj;
    }

    public static MessageObject createDateHeader(int currentAccount, MessageObject baseMsg, int stableId) {
        TLRPC.Message dateMsg = new TLRPC.TL_message();
        dateMsg.message = LocaleController.formatDateChat(baseMsg.messageOwner.date);
        dateMsg.id = 0;
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(((long) baseMsg.messageOwner.date) * 1000);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        dateMsg.date = (int) (calendar.getTimeInMillis() / 1000);
        MessageObject dateObj = new MessageObject(currentAccount, dateMsg, false, false);
        dateObj.type = MessageObject.TYPE_DATE;
        dateObj.contentType = 1;
        dateObj.isDateObject = true;
        dateObj.stableId = stableId;
        return dateObj;
    }


    static MessageObject createReplacementFor(int account, MessageObject old, MessageObject source) {
        TLRPC.Message message = copyMessage(source.messageOwner);
        message.id = old.getId();
        message.realId = old.getRealId();
        message.dialog_id = old.getDialogId();
        MessageObject replacement = new MessageObject(account, message, old.replyMessageObject, null, null, null, null, true, true, 0, false, false, false, ChatActivity.SEARCH_FEED);
        replacement.isPrimaryGroupMessage = old.isPrimaryGroupMessage;
        replacement.localGroupId = old.localGroupId;
        replacement.copyStableParams(old);
        return replacement;
    }
    public static MessageObject forNativeActions(int account, MessageObject source) {
        TLRPC.Message message = copyMessage(source.messageOwner);
        message.id = source.getRealId();
        message.realId = 0;
        message.dialog_id = source.getDialogId();
        MessageObject result = new MessageObject(account, message, source.replyMessageObject, null, null, null, null, true, true, 0, false, false, false, ChatActivity.SEARCH_FEED);
        result.copyStableParams(source);
        return result;
    }
    public static TLRPC.TL_message copyMessage(TLRPC.Message source) {
        TLRPC.TL_message message = new TLRPC.TL_message();
        message.id = source.id;
        message.from_id = source.from_id;
        message.from_boosts_applied = source.from_boosts_applied;
        message.peer_id = source.peer_id;
        message.saved_peer_id = source.saved_peer_id;
        message.date = source.date;
        message.expire_date = source.expire_date;
        message.action = source.action;
        message.message = source.message;
        message.media = source.media;
        message.flags = source.flags;
        message.flags2 = source.flags2;
        message.mentioned = source.mentioned;
        message.media_unread = source.media_unread;
        message.out = source.out;
        message.unread = source.unread;
        message.entities = source.entities;
        message.via_bot_name = source.via_bot_name;
        message.reply_markup = source.reply_markup;
        message.views = source.views;
        message.forwards = source.forwards;
        message.replies = source.replies;
        message.edit_date = source.edit_date;
        message.silent = source.silent;
        message.post = source.post;
        message.from_scheduled = source.from_scheduled;
        message.legacy = source.legacy;
        message.edit_hide = source.edit_hide;
        message.pinned = source.pinned;
        message.fwd_from = source.fwd_from;
        message.via_bot_id = source.via_bot_id;
        message.via_business_bot_id = source.via_business_bot_id;
        message.reply_to = source.reply_to;
        message.post_author = source.post_author;
        message.grouped_id = source.grouped_id;
        message.reactions = source.reactions;
        message.restriction_reason = source.restriction_reason;
        message.ttl_period = source.ttl_period;
        message.quick_reply_shortcut_id = source.quick_reply_shortcut_id;
        message.effect = source.effect;
        message.noforwards = source.noforwards;
        message.invert_media = source.invert_media;
        message.offline = source.offline;
        message.factcheck = source.factcheck;
        message.send_state = source.send_state;
        message.fwd_msg_id = source.fwd_msg_id;
        message.params = source.params;
        message.random_id = source.random_id;
        message.local_id = source.local_id;
        message.attachPath = source.attachPath;
        message.dialog_id = source.dialog_id;
        message.ttl = source.ttl;
        message.destroyTime = source.destroyTime;
        message.destroyTimeMillis = source.destroyTimeMillis;
        message.layer = source.layer;
        message.seq_in = source.seq_in;
        message.seq_out = source.seq_out;
        message.with_my_score = source.with_my_score;
        message.replyMessage = source.replyMessage;
        message.reqId = source.reqId;
        message.realId = source.realId;
        message.stickerVerified = source.stickerVerified;
        message.isThreadMessage = source.isThreadMessage;
        message.voiceTranscription = source.voiceTranscription;
        message.voiceTranscriptionOpen = source.voiceTranscriptionOpen;
        message.voiceTranscriptionRated = source.voiceTranscriptionRated;
        message.voiceTranscriptionFinal = source.voiceTranscriptionFinal;
        message.voiceTranscriptionForce = source.voiceTranscriptionForce;
        message.voiceTranscriptionId = source.voiceTranscriptionId;
        message.premiumEffectWasPlayed = source.premiumEffectWasPlayed;
        message.originalLanguage = source.originalLanguage;
        message.translatedToLanguage = source.translatedToLanguage;
        message.translatedText = source.translatedText;
        message.replyStory = source.replyStory;
        message.quick_reply_shortcut = source.quick_reply_shortcut;
        message.reactions_are_possible = source.reactions_are_possible;
        message.video_processing_pending = source.video_processing_pending;
        message.report_delivery_until_date = source.report_delivery_until_date;
        message.paid_message_stars = source.paid_message_stars;
        message.suggested_post = source.suggested_post;
        message.paid_suggested_post_stars = source.paid_suggested_post_stars;
        message.paid_suggested_post_ton = source.paid_suggested_post_ton;
        message.schedule_repeat_period = source.schedule_repeat_period;
        message.from_rank = source.from_rank;
        message.guestchat_via_from = source.guestchat_via_from;
        message.rich_message = source.rich_message;
        return message;
    }
}
