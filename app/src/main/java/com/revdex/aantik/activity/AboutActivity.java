package com.revdex.aantik.activity;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import com.revdex.aantik.R;
import java.util.ArrayList;
import java.util.List;

/* JADX INFO: loaded from: classes3.dex */
public class AboutActivity extends AppCompatActivity {
    @Override // androidx.fragment.app.FragmentActivity, androidx.activity.ComponentActivity, androidx.core.app.ComponentActivity, android.app.Activity
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);
        Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("All Contributor");
        }
        toolbar.setNavigationOnClickListener(new View.OnClickListener() { // from class: com.revdex.aantik.activity.AboutActivity$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                AboutActivity.this.m108lambda$onCreate$0$comrevdexaantikactivityAboutActivity(view);
            }
        });
        ListView listView = (ListView) findViewById(R.id.about_list);
        List<Credit> credits = new ArrayList<>();
        credits.add(new Credit("Antik", "RePairip Enigne Developer", R.drawable.antik));
        credits.add(new Credit("Muhammed Imon", "Runtime Pairip Filter Creator", R.drawable.muhammed));
        credits.add(new Credit("NullPointerException", "Pairip Restore Dex From NullRe", R.drawable.nullre));
        credits.add(new Credit("Amazing Scripts", "Pairip VMLogger", R.drawable.amazingscripts));
        listView.setAdapter((ListAdapter) new CreditAdapter(credits));
    }

    /* JADX INFO: renamed from: lambda$onCreate$0$com-revdex-aantik-activity-AboutActivity, reason: not valid java name */
    /* synthetic */ void m108lambda$onCreate$0$comrevdexaantikactivityAboutActivity(View v) {
        finish();
    }

    private static class Credit {
        int avatarRes;
        String desc;
        String name;

        Credit(String name, String desc, int avatarRes) {
            this.name = name;
            this.desc = desc;
            this.avatarRes = avatarRes;
        }
    }

    private class CreditAdapter extends BaseAdapter {
        List<Credit> items;

        CreditAdapter(List<Credit> items) {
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

        @Override // android.widget.Adapter
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(AboutActivity.this).inflate(R.layout.item_about_credit, parent, false);
            }
            Credit credit = this.items.get(position);
            TextView name = (TextView) convertView.findViewById(R.id.credit_name);
            TextView desc = (TextView) convertView.findViewById(R.id.credit_desc);
            ImageView avatar = (ImageView) convertView.findViewById(R.id.credit_avatar);
            name.setText(credit.name);
            desc.setText(credit.desc);
            avatar.setImageResource(credit.avatarRes);
            return convertView;
        }
    }
}
