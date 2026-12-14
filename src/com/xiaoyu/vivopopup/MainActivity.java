package com.xiaoyu.vivopopup;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private TextView status;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFFF5F6F8);
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(dpi(24), dpi(56), dpi(24), dpi(24));
        sv.addView(ll);

        TextView t = new TextView(this);
        t.setText("vivo 耳机弹窗");
        t.setTextSize(27);
        t.setTextColor(0xFF101114);
        t.setTypeface(null, 1);
        ll.addView(t);

        TextView d = new TextView(this);
        d.setText("\n耳机一连上，就在屏幕上方弹出 vivo 风格的连接卡片。\n\n按顺序做完下面两步，再点「开启」就行。");
        d.setTextSize(15);
        d.setTextColor(0xFF6B7280);
        d.setLineSpacing(0, 1.25f);
        ll.addView(d);

        // ── 耳机名称设置 ──
        final SharedPreferences sp = getSharedPreferences("cfg", MODE_PRIVATE);

        TextView lbl = new TextView(this);
        lbl.setText("弹窗上显示的耳机名称");
        lbl.setTextSize(14);
        lbl.setTextColor(0xFF6B7280);
        lbl.setPadding(0, dpi(24), 0, dpi(6));
        ll.addView(lbl);

        final EditText nameBox = new EditText(this);
        nameBox.setText(sp.getString("name", "vivo TWS 4"));
        nameBox.setHint("vivo TWS 4");
        nameBox.setTextSize(18);
        nameBox.setSingleLine(true);
        nameBox.setPadding(dpi(14), dpi(12), dpi(14), dpi(12));
        GradientDrawable nbg = new GradientDrawable();
        nbg.setColor(0xFFFFFFFF);
        nbg.setCornerRadius(dpi(12));
        nbg.setStroke(dpi(1), 0xFFE5E7EB);
        nameBox.setBackground(nbg);
        ll.addView(nameBox);

        ll.addView(btn("保存名称", 0xFF6B7280, new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = nameBox.getText().toString().trim();
                if (s.isEmpty()) s = "vivo TWS 4";
                sp.edit().putString("name", s).apply();
                toast("已保存：" + s + "，下次弹窗生效");
            }
        }));

        status = new TextView(this);
        status.setTextSize(14);
        status.setPadding(0, dpi(20), 0, dpi(20));
        ll.addView(status);

        ll.addView(btn("① 授予悬浮窗权限", 0xFF2563EB, new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                } catch (Throwable e) { toast("打开失败，去设置里手动给悬浮窗权限"); }
            }
        }));

        ll.addView(btn("② 授予「附近的设备」权限", 0xFF2563EB, new View.OnClickListener() {
            @Override public void onClick(View v) { askPerm(); }
        }));

        ll.addView(btn("③ 开启弹窗", 0xFF12B76A, new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(MainActivity.this)) {
                    toast("先做第①步：授予悬浮窗权限"); return;
                }
                try {
                    Intent i = new Intent(MainActivity.this, PopupService.class);
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
                    else startService(i);
                    toast("已开启，接一下耳机试试");
                } catch (Throwable e) { toast("启动失败：" + e); }
                refresh();
            }
        }));

        ll.addView(btn("预览一下效果", 0xFF6B7280, new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent i = new Intent(MainActivity.this, PopupService.class);
                    i.putExtra("preview", true);
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
                    else startService(i);
                } catch (Throwable e) { toast("预览失败：" + e); }
            }
        }));

        ll.addView(btn("停止", 0xFFDC2626, new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { stopService(new Intent(MainActivity.this, PopupService.class)); } catch (Throwable e) {}
                toast("已停止");
                refresh();
            }
        }));

        TextView tip = new TextView(this);
        tip.setText("\n提示：这个弹窗是 App 自己画的，不是系统原生的。\n荣耀、OPPO、任何品牌耳机连上都会弹。");
        tip.setTextSize(13);
        tip.setTextColor(0xFF9CA3AF);
        tip.setLineSpacing(0, 1.3f);
        ll.addView(tip);

        setContentView(sv);

        if (Build.VERSION.SDK_INT >= 33) {
            try { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7); } catch (Throwable e) {}
        }
        askPerm();
    }

    private void askPerm() {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                if (checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"}, 8);
                }
            } catch (Throwable e) {}
        }
        refresh();
    }

    private void refresh() {
        StringBuilder sb = new StringBuilder();
        boolean ov = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        sb.append(ov ? "✓ 悬浮窗权限已给" : "✗ 悬浮窗权限未给");
        sb.append("\n");
        boolean bt = true;
        if (Build.VERSION.SDK_INT >= 31) {
            try { bt = checkSelfPermission("android.permission.BLUETOOTH_CONNECT") == PackageManager.PERMISSION_GRANTED; }
            catch (Throwable e) {}
        }
        sb.append(bt ? "✓ 蓝牙权限已给" : "✗ 蓝牙权限未给");
        status.setText(sb.toString());
        status.setTextColor(ov && bt ? 0xFF12B76A : 0xFFDC2626);
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private Button btn(String txt, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(txt);
        b.setTextColor(Color.WHITE);
        b.setTextSize(16);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dpi(14));
        b.setBackground(g);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpi(54));
        p.bottomMargin = dpi(12);
        b.setLayoutParams(p);
        return b;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private int dpi(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }
}
