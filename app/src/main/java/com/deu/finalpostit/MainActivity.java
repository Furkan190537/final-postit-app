package com.deu.finalpostit;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private WebView webView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (SyncStore.isConfigured(this)) {
            showDashboard();
        } else {
            showSetupScreen();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (SyncStore.isConfigured(this)) {
            PostItWidgetProvider.triggerSync(this);
        }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void showSetupScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0F172A"));
        root.setPadding(dp(24), dp(48), dp(24), dp(24));

        TextView title = new TextView(this);
        title.setText("Final Post-It Kurulumu");
        title.setTextColor(Color.parseColor("#FEF08A"));
        title.setTextSize(22);
        title.setPadding(0, 0, 0, dp(10));
        root.addView(title);

        TextView desc = new TextView(this);
        desc.setText("PC'deki QR kurulum sayfasından okuttuğun / kopyaladığın linki aşağıya 1 kez yapıştır ve Bağla'ya bas.\n\nBağlandıktan sonra ana ekrana Final Post-It widget'ını ekleyebilirsin!");
        desc.setTextColor(Color.parseColor("#CBD5E1"));
        desc.setTextSize(14);
        desc.setPadding(0, 0, 0, dp(18));
        root.addView(desc);

        EditText input = new EditText(this);
        input.setHint("https://furkan190537.github.io/final-programi/...#gist=...&token=...");
        input.setHintTextColor(Color.parseColor("#64748B"));
        input.setTextColor(Color.WHITE);
        input.setBackgroundColor(Color.parseColor("#1E293B"));
        input.setPadding(dp(12), dp(12), dp(12), dp(12));
        input.setMinLines(3);
        root.addView(input);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(14), 0, 0);

        Button pasteBtn = new Button(this);
        pasteBtn.setText("Panodan Yapıştır");
        pasteBtn.setBackgroundColor(Color.parseColor("#334155"));
        pasteBtn.setTextColor(Color.WHITE);
        pasteBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip()) {
                ClipData.Item item = cm.getPrimaryClip().getItemAt(0);
                if (item != null && item.getText() != null) {
                    input.setText(item.getText().toString().trim());
                }
            }
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = dp(8);
        btnRow.addView(pasteBtn, lp1);

        Button saveBtn = new Button(this);
        saveBtn.setText("Bağla ve Başlat");
        saveBtn.setBackgroundColor(Color.parseColor("#FACC15"));
        saveBtn.setTextColor(Color.parseColor("#0F172A"));
        saveBtn.setOnClickListener(v -> {
            String link = input.getText().toString().trim();
            if (SyncStore.saveFromLink(this, link)) {
                Toast.makeText(this, "Bağlandı! Widget güncelleniyor...", Toast.LENGTH_SHORT).show();
                PostItWidgetProvider.triggerSync(this);
                showDashboard();
            } else {
                Toast.makeText(this, "Linkte gist ve token bulunamadı. QR linkini tam yapıştır.", Toast.LENGTH_LONG).show();
            }
        });
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnRow.addView(saveBtn, lp2);

        root.addView(btnRow);
        setContentView(root);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void showDashboard() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0F172A"));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Color.parseColor("#1E293B"));
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(8), dp(12), dp(8));

        TextView lbl = new TextView(this);
        lbl.setText("Final Programı (PC Senkron)");
        lbl.setTextColor(Color.parseColor("#FEF08A"));
        lbl.setTextSize(15);
        bar.addView(lbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button relBtn = new Button(this);
        relBtn.setText("↻");
        relBtn.setBackgroundColor(Color.parseColor("#334155"));
        relBtn.setTextColor(Color.WHITE);
        relBtn.setOnClickListener(v -> {
            if (webView != null) webView.reload();
            PostItWidgetProvider.triggerSync(this);
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(44), dp(36));
        blp.rightMargin = dp(6);
        bar.addView(relBtn, blp);

        Button cfgBtn = new Button(this);
        cfgBtn.setText("Link");
        cfgBtn.setBackgroundColor(Color.parseColor("#334155"));
        cfgBtn.setTextColor(Color.WHITE);
        cfgBtn.setOnClickListener(v -> showSetupScreen());
        bar.addView(cfgBtn, new LinearLayout.LayoutParams(dp(64), dp(36)));

        root.addView(bar);

        webView = new WebView(this);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);
        webView.setBackgroundColor(Color.parseColor("#0F172A"));
        webView.setWebViewClient(new WebViewClient());
        webView.loadUrl(SyncStore.getFullUrl(this));

        root.addView(webView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }
}
