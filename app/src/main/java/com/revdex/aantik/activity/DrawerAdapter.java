package com.revdex.aantik.activity;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.widget.SwitchCompat;
import com.revdex.aantik.R;
import java.util.List;

/* JADX INFO: loaded from: classes3.dex */
public class DrawerAdapter extends BaseAdapter {
    private Context context;
    private List<DrawerItem> items;

    public enum ItemType {
        NORMAL,
        SWITCH,
        HEADER
    }

    public interface OnCheckedChangeListener {
        void onCheckedChanged(boolean z);
    }

    public static class DrawerItem {
        int iconRes;
        OnCheckedChangeListener listener;
        boolean switchValue;
        String text;
        ItemType type;

        public DrawerItem(ItemType type, String text) {
            this.type = type;
            this.text = text;
        }

        public DrawerItem(ItemType type, int iconRes, String text) {
            this.type = type;
            this.iconRes = iconRes;
            this.text = text;
        }

        public DrawerItem(ItemType type, int iconRes, String text, boolean switchValue, OnCheckedChangeListener listener) {
            this.type = type;
            this.iconRes = iconRes;
            this.text = text;
            this.switchValue = switchValue;
            this.listener = listener;
        }
    }

    public DrawerAdapter(Context context, List<DrawerItem> items) {
        this.context = context;
        this.items = items;
    }

    @Override // android.widget.Adapter
    public int getCount() {
        return this.items.size();
    }

    @Override // android.widget.Adapter
    public Object getItem(int position) {
        return this.items.get(position);
    }

    @Override // android.widget.Adapter
    public long getItemId(int position) {
        return position;
    }

    @Override // android.widget.BaseAdapter, android.widget.Adapter
    public int getItemViewType(int position) {
        return this.items.get(position).type.ordinal();
    }

    @Override // android.widget.BaseAdapter, android.widget.Adapter
    public int getViewTypeCount() {
        return ItemType.values().length;
    }

    @Override // android.widget.Adapter
    public View getView(int position, View convertView, ViewGroup parent) {
        int layoutRes;
        final DrawerItem item = this.items.get(position);
        if (convertView == null) {
            if (item.type == ItemType.HEADER) {
                layoutRes = R.layout.drawer_item_header;
            } else if (item.type == ItemType.SWITCH) {
                layoutRes = R.layout.drawer_item_switch;
            } else {
                layoutRes = R.layout.drawer_item_normal;
            }
            convertView = LayoutInflater.from(this.context).inflate(layoutRes, parent, false);
        }
        TextView textView = (TextView) convertView.findViewById(R.id.item_text);
        textView.setText(item.text);
        if (item.type != ItemType.HEADER) {
            ImageView iconView = (ImageView) convertView.findViewById(R.id.item_icon);
            if (item.iconRes != 0) {
                iconView.setImageResource(item.iconRes);
                iconView.setVisibility(0);
            } else {
                iconView.setVisibility(8);
            }
        }
        if (item.type == ItemType.SWITCH) {
            final SwitchCompat switchView = (SwitchCompat) convertView.findViewById(R.id.item_switch);
            switchView.setOnCheckedChangeListener(null);
            switchView.setChecked(item.switchValue);
            switchView.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.revdex.aantik.activity.DrawerAdapter$$ExternalSyntheticLambda0
                @Override // android.widget.CompoundButton.OnCheckedChangeListener
                public final void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                    DrawerAdapter.lambda$getView$0(item, compoundButton, z);
                }
            });
            convertView.setOnClickListener(new View.OnClickListener() { // from class: com.revdex.aantik.activity.DrawerAdapter$$ExternalSyntheticLambda1
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    switchView.performClick();
                }
            });
        }
        return convertView;
    }

    static /* synthetic */ void lambda$getView$0(DrawerItem item, CompoundButton buttonView, boolean isChecked) {
        item.switchValue = isChecked;
        if (item.listener != null) {
            item.listener.onCheckedChanged(isChecked);
        }
    }
}
