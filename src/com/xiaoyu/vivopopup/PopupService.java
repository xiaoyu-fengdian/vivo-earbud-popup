package com.xiaoyu.vivopopup;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import java.util.HashSet;
import java.util.Set;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/** 监听蓝牙连接，命中就弹模仿 vivo 的卡片 */
public class PopupService extends Service {

    private WindowManager wm;
    private EarbudView popup;
    private WindowManager.LayoutParams lp;
    private final Handler h = new Handler(Looper.getMainLooper());
    private BroadcastReceiver rx;
    private String lastName = "vivo TWS 4";
    private final Set<String> lastConnected = new HashSet<String>();
    private Runnable poller;
    private boolean firstPoll = true;

    @Override public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        startFg();

        Log.i("VP", "service created");
        rx = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED.equals(i.getAction())
                        || BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED.equals(i.getAction())) {
                    if (i.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) == BluetoothProfile.STATE_CONNECTED) {
                        Log.i("VP", "profile connected"); show();
                    }
                    return;
                }
                if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(i.getAction())) {
                    Log.i("VP", "acl connected");
                    String nm = "耳机";
                    try {
                        BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                        if (d != null) {
                            try { nm = d.getAlias(); } catch (Throwable t) { nm = d.getName(); }
                            if (nm == null || nm.trim().isEmpty()) nm = d.getAddress();
                        }
                    } catch (Throwable ignore) {}
                    lastName = nm;
                    show();
                }
            }
        };
        IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED);
        f.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        f.addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
        try { registerReceiver(rx, f); } catch (Throwable t) { Log.e("VP", "reg fail", t); }
        startPolling();
    }

    private void startFg() {
        String ch = "popup";
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(ch, "耳机弹窗", NotificationManager.IMPORTANCE_MIN);
            c.setShowBadge(false);
            nm.createNotificationChannel(c);
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, ch) : new Notification.Builder(this);
        b.setContentTitle("vivo 耳机弹窗").setContentText("正在监听耳机连接")
         .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
         .setOngoing(true);
        startForeground(1001, b.build());
    }

    private void show() {
        h.post(new Runnable() { @Override public void run() {
            try {
                // 防抖：一次连接会来三四个广播，正在显示就直接忽略
                if (popup != null) { Log.i("VP", "debounce skip"); return; }

                final EarbudView v = new EarbudView(PopupService.this);
                String nm = getSharedPreferences("cfg", MODE_PRIVATE).getString("name", "vivo TWS 4");
                Log.i("VP", "show name=" + nm);
                v.setDevice(nm, 86, 84);

                int type = Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE;

                lp = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        dp(230), type,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT);
                lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                lp.y = dp(28);

                wm.addView(v, lp);
                popup = v;
                Log.i("VP", "addView ok");

                v.setAlpha(0f);
                v.setPivotY(0f);
                v.setScaleY(0.88f);
                v.animate().alpha(1f).scaleY(1f).setDuration(300).start();

                h.postDelayed(new Runnable() { @Override public void run() {
                    if (popup != v) return;
                    v.animate().alpha(0f).scaleY(0.94f).setDuration(260)
                     .withEndAction(new Runnable() { @Override public void run() {
                         if (popup == v) {
                             try { wm.removeView(v); } catch (Throwable t) {}
                             popup = null;
                         }
                     }}).start();
                }}, 3600);
            } catch (Throwable t) { Log.e("VP", "show failed", t); }
        }});
    }

    /** API 31+ 才有 isConnected()，低版本走反射兜底 */
    private boolean isConnected(BluetoothDevice d) {
        try {
            java.lang.reflect.Method m = BluetoothDevice.class.getMethod("isConnected");
            Object r = m.invoke(d);
            return (r instanceof Boolean) && ((Boolean) r);
        } catch (Throwable t) { return false; }
    }

    /** 每 2 秒查一次已配对设备的连接状态 —— 不依赖系统广播 */
    private void startPolling() {
        poller = new Runnable() {
            @Override public void run() {
                try {
                    BluetoothManager bm = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
                    BluetoothAdapter ba = bm == null ? null : bm.getAdapter();
                    if (ba != null && ba.isEnabled()) {
                        Set<BluetoothDevice> bonded = ba.getBondedDevices();
                        Set<String> now = new HashSet<String>();
                        String hit = null;
                        for (BluetoothDevice d : bonded) {
                            try {
                                if (isConnected(d)) {
                                    now.add(d.getAddress());
                                    if (!lastConnected.contains(d.getAddress())) hit = d.getAddress();
                                }
                            } catch (Throwable ignore) {}
                        }
                        Log.i("VP", "poll bonded=" + (bonded == null ? 0 : bonded.size())
                                + " conn=" + now.size() + " first=" + firstPoll);
                        if (hit != null) {
                            Log.i("VP", "poll hit " + hit);
                            show();
                        }
                        lastConnected.clear();
                        lastConnected.addAll(now);
                    } else {
                        lastConnected.clear();
                    }
                    firstPoll = false;
                } catch (Throwable t) { Log.e("VP", "poll err", t); }
                h.postDelayed(this, 2000);
            }
        };
        h.postDelayed(poller, 1500);
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override public void onDestroy() {
        try { if (poller != null) h.removeCallbacks(poller); } catch (Throwable t) {}
        try { if (rx != null) unregisterReceiver(rx); } catch (Throwable t) {}
        try { if (popup != null) wm.removeView(popup); } catch (Throwable t) {}
        popup = null;
        super.onDestroy();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Log.i("VP", "onStartCommand preview=" + (intent != null && intent.getBooleanExtra("preview", false)));
        if (intent != null && intent.getBooleanExtra("preview", false)) {
            h.postDelayed(new Runnable() { @Override public void run() { show(); } }, 200);
        }
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
