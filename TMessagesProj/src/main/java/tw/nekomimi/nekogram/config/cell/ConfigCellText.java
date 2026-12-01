package tw.nekomimi.nekogram.config.cell;

import static org.telegram.messenger.LocaleController.getString;

import tw.nekomimi.nekogram.MeeroStrings;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.ui.Cells.TextSettingsCell;

import tw.nekomimi.nekogram.config.CellGroup;

public class ConfigCellText extends AbstractConfigCell implements WithKey, WithOnClick {
    private final String key;
    private final String value;
    private final Runnable onClick;
    private boolean enabled = true;
    private TextSettingsCell cell;

    public ConfigCellText(String key, String customValue, Runnable onClick) {
        this.key = key;
        this.value = (customValue == null) ? "" : customValue;
        this.onClick = onClick;
    }

    public ConfigCellText(String key, Runnable onClick) {
        this(key, null, onClick);
    }

    public int getType() {
        return CellGroup.ITEM_TYPE_TEXT_SETTINGS_CELL;
    }

    public String getKey() {
        return key;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (this.cell != null) this.cell.setEnabled(this.enabled);
    }

    public void onBindViewHolder(RecyclerView.ViewHolder holder) {
        TextSettingsCell cell = (TextSettingsCell) holder.itemView;
        this.cell = cell;
        String title = MeeroStrings.title(key);
        boolean navigation = tw.nekomimi.nekogram.MeeroGlassTheme.enabled() && ("MeeroPillStackSettings".equals(key) || "MeeroTopBarSizes".equals(key) || "MeeroPlayer".equals(key));
        if (navigation) {
            cell.setTextAndIcon(title, org.telegram.messenger.R.drawable.baseline_keyboard_arrow_left_24, cellGroup.needSetDivider(this));
            cell.getValueImageView().setRotation(org.telegram.messenger.LocaleController.isRTL ? 0 : 180);
            cell.getValueImageView().setColorFilter(tw.nekomimi.nekogram.MeeroIosSettings.secondary());
        } else {
            cell.getValueImageView().setRotation(0);
            cell.setTextAndValue(title, value, cellGroup.needSetDivider(this));
        }
        cell.setEnabled(enabled);
    }

    public void onClick() {
        if (!enabled) return;
        if (onClick != null) {
            try {
                onClick.run();
            } catch (Exception ignored) {}
        }
    }
}
