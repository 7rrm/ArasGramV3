package tw.nekomimi.nekogram.settings;

import android.content.Context;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import org.telegram.messenger.R;
import org.telegram.ui.Cells.TextCell;
import tw.nekomimi.nekogram.MeeroWhisper;

/** Personal in-process bot features. */
public class MeeroUserBotActivity extends BaseNekoSettingsActivity {
    private int whisperRow, removalRow;
    @Override protected String getActionBarTitle() { return org.telegram.messenger.LocaleController.getString(R.string.HmsaUserbot); }
    @Override protected void updateRows() { super.updateRows(); whisperRow=addRow(); removalRow=addRow(); }
    @Override protected BaseListAdapter createAdapter(Context c) { return new Adapter(c); }
    @Override protected void onItemClick(View view,int position,float x,float y) {
        if(position==whisperRow) presentFragment(new MeeroWhisperSettingsActivity());
        else if(position==removalRow) presentFragment(new MeeroMemberRemovalActivity());
    }
    private class Adapter extends BaseListAdapter {
        Adapter(Context context) { super(context); }
        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            super.onBindViewHolder(holder, position);
            // The list owns the outer inset. Do not draw a second inset pill
            // inside that section: fill the row's complete bounds instead.
            android.graphics.drawable.GradientDrawable fill = new android.graphics.drawable.GradientDrawable();
            fill.setColor(tw.nekomimi.nekogram.MeeroIosSettings.enabled()
                    ? tw.nekomimi.nekogram.MeeroIosSettings.surface()
                    : getThemedColor(org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhite));
            float r = org.telegram.messenger.AndroidUtilities.dpf2(18);
            boolean first = position == whisperRow;
            fill.setCornerRadii(first ? new float[]{r,r,r,r,0,0,0,0} : new float[]{0,0,0,0,r,r,r,r});
            holder.itemView.setBackground(fill);
        }
        @Override public boolean isEnabled(RecyclerView.ViewHolder holder) { return true; }
        @Override public int getItemViewType(int position) { return TYPE_TEXT; }
        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder,int position,boolean payload) {
            ((TextCell)holder.itemView).setTextAndIcon(org.telegram.messenger.LocaleController.getString(position==removalRow?R.string.MeeroPurgeTitle:R.string.HmsaWhisper),R.drawable.input_reply_solar,position==whisperRow);
        }
    }
}
