/* MeeroX integration of exteraGram feed presentation options. */
@file:JvmName("FeedUiPreferences")
package com.exteragram.messenger.feed
import tw.nekomimi.nekogram.NekoConfig
var showFeedTab: Boolean
    get() = NekoConfig.meeroSecondTab.Int() == 1
    set(value) { if (value) NekoConfig.meeroSecondTab.setConfigInt(1) else if (showFeedTab) NekoConfig.meeroSecondTab.setConfigInt(0) }
var widePostsInFeed: Boolean
    get() = NekoConfig.meeroFeedWidePosts.Bool()
    set(value) { NekoConfig.meeroFeedWidePosts.setConfigBool(value) }
var showFeedUnreadCounter: Boolean
    get() = NekoConfig.meeroFeedUnreadCounter.Bool()
    set(value) { NekoConfig.meeroFeedUnreadCounter.setConfigBool(value) }
