/* Modified exteraGram feed preferences host. GPL-3.0-or-later; see EXTERAGRAM_IMPORTED_TERMS.md. */
package com.exteragram.messenger.feed.ui

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import androidx.core.util.Consumer
import androidx.recyclerview.widget.LinearLayoutManager
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.RecyclerListView
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Components.UniversalRecyclerView

abstract class FeedPreferencesActivity : BaseFragment() {
    internal lateinit var listView: UniversalRecyclerView
    protected lateinit var layoutManager: LinearLayoutManager
    abstract fun getTitle(): String
    protected abstract fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter)
    protected open fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {}
    protected open fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean = false

    override fun createView(context: Context): View {
        actionBar.setAlignGlassToContent(true)
        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setTitle(getTitle())
        actionBar.setAllowOverlayTitle(false)
        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) { if (id == -1) finishFragment() }
        })
        val root = FrameLayout(context)
        root.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray))
        fragmentView = root
        listView = UniversalRecyclerView(this, ::fillItems, ::onClick, ::onLongClick)
        listView.setSections()
        listView.adapter.setApplyBackground(false)
        listView.clipToPadding = false
        // Keep RecyclerView and UniversalRecyclerView on the same attached manager.
        layoutManager = listView.layoutManager
        root.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))
        return root
    }
    override fun isSupportEdgeToEdge(): Boolean = true
    override fun getListViewForSimpleGlass(): RecyclerListView? = if (::listView.isInitialized) listView else null
    override fun onResume() { super.onResume(); if (::listView.isInitialized) listView.adapter?.update(true) }
    internal fun uCheck(id: Int, text: CharSequence, checked: Boolean, subtext: CharSequence? = null, linkAlias: String? = null): UItem =
        UItem.asButtonCheck(id, text, subtext).setChecked(checked)
    internal fun uButton(id: Int, text: CharSequence, icon: Int = 0, accent: Boolean = false, searchable: Boolean = true): UItem =
        UItem.asButton(id, icon, text).apply { if (accent) accent() }
    internal fun toggleBooleanSettingAndRefresh(item: UItem, stateSetter: Consumer<Boolean>) {
        val value = !item.checked
        stateSetter.accept(value)
        item.setChecked(value)
        listView.adapter?.update(true)
    }
}
