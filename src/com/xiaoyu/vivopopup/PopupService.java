package com.xiaoyu.vivopopup;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 监听蓝牙连接，命中就弹模仿 vivo 的卡片 */
public class PopupService extends Service {

    private static final String TAG = "VP";
    private static final UUID BATT_SVC = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb");
    private static final UUID BATT_CHR = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb");

    private WindowManager wm;
    private EarbudView popup;
    private WindowManager.LayoutParams lp;
    private final Handler h = new Handler(Looper.getMainLooper());
    private BroadcastReceiver rx;
    private final Set<String> lastConnected = new HashSet<String>();
    private final Map<String, Integer> batCache = new HashMap<String, Integer>();
    private Runnable poller;
    private BluetoothGatt gatt;

    @Override public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        startFg();

        Log.i(TAG, "service created");
        rx = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                BluetoothDevice d = null;
                try { d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE); } catch (Throwable t) {}

                if (BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED.equals(i.getAction())
                        || BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED.equals(i.getAction())) {
                    if (i.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) == BluetoothProfile.STATE_CONNECTED) {
                        Log.i(TAG, "profile connected");
                        show(d);
                    }
                    return;
                }
                if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(i.getAction())) {
                    Log.i(TAG, "acl connected");
                    show(d);
                }
            }
        };
        IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED);
        f.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        f.addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
        try { registerReceiver(rx, f); } catch (Throwable t) { Log.e(TAG, "reg fail", t); }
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

    private void show() { show(null); }

    private void show(final BluetoothDevice dev) {
        h.post(new Runnable() { @Override public void run() {
            try {
                if (popup != null) { Log.i(TAG, "debounce skip"); return; }

                final EarbudView v = new EarbudView(PopupService.this);
                final String nm = getSharedPreferences("cfg", MODE_PRIVATE).getString("name", "vivo TWS 4");

                String addr = null;
                try { if (dev != null) addr = dev.getAddress(); } catch (Throwable t) {}
                Integer cached = addr == null ? null : batCache.get(addr);
                int bat = cached == null ? 86 : cached.intValue();
                Log.i(TAG, "show name=" + nm + " cacheBat=" + cached);
                v.setDevice(nm, bat, bat);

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
                Log.i(TAG, "addView ok");

                v.setAlpha(0f);
                v.setPivotY(0f);
                v.setScaleY(0.88f);
                v.animate().alpha(1f).scaleY(1f).setDuration(300).start();

                if (dev != null && cached == null) readBattery(dev, v, nm, addr);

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
            } catch (Throwable t) { Log.e(TAG, "show failed", t); }
        }});
    }

    /** 通过标准 Battery Service (0x180F / 0x2A19) 读一次电量，读不到就保持默认值 */
    private void readBattery(final BluetoothDevice dev, final EarbudView v,
                             final String nm, final String addr) {
        try {
            if (gatt != null) { try { gatt.disconnect(); gatt.close(); } catch (Throwable t) {} gatt = null; }

            gatt = dev.connectGatt(this, false, new BluetoothGattCallback() {
                @Override public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
                    Log.i(TAG, "gatt state=" + newState + " status=" + status);
                    if (newState == BluetoothGatt.STATE_CONNECTED) {
                        try { g.discoverServices(); } catch (Throwable t) {}
                    } else if (newState == BluetoothGatt.STATE_DISCONNECTED) {
                        try { g.close(); } catch (Throwable t) {}
                    }
                }

                @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
                    try {
                        for (BluetoothGattService s : g.getServices()) {
                            if (!BATT_SVC.equals(s.getUuid())) continue;
                            BluetoothGattCharacteristic ch = s.getCharacteristic(BATT_CHR);
                            if (ch != null) {
                                Log.i(TAG, "battery char found");
                                g.readCharacteristic(ch);
                            }
                        }
                    } catch (Throwable t) { Log.e(TAG, "disc fail", t); }
                }

                @Override public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic ch, int status) {
                    try {
                        if (status == BluetoothGatt.GATT_SUCCESS && BATT_CHR.equals(ch.getUuid())) {
                            byte[] val = ch.getValue();
                            if (val != null && val.length > 0) {
                                final int pct = Math.max(0, Math.min(100, val[0] & 0xFF));
                                Log.i(TAG, "battery=" + pct);
                                if (addr != null) batCache.put(addr, pct);
                                h.post(new Runnable() { @Override public void run() {
                                    if (popup == v) v.setDevice(nm, pct, pct);
                                }});
                            }
                        }
                    } catch (Throwable t) {}
                    try { g.disconnect(); g.close(); } catch (Throwable t) {}
                }
            });
        } catch (Throwable t) { Log.e(TAG, "gatt err", t); }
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
                        BluetoothDevice hitDev = null;
                        for (BluetoothDevice d : bonded) {
                            try {
                                if (isConnected(d)) {
                                    now.add(d.getAddress());
                                    if (!lastConnected.contains(d.getAddress())) hitDev = d;
                                }
                            } catch (Throwable ignore) {}
                        }
                        Log.i(TAG, "poll bonded=" + (bonded == null ? 0 : bonded.size())
                                + " conn=" + now.size());
                        if (hitDev != null) {
                            Log.i(TAG, "poll hit " + hitDev.getAddress());
                            show(hitDev);
                        }
                        lastConnected.clear();
                        lastConnected.addAll(now);
                    } else {
                        lastConnected.clear();
                    }
                } catch (Throwable t) { Log.e(TAG, "poll err", t); }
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
        try { if (gatt != null) { gatt.disconnect(); gatt.close(); } } catch (Throwable t) {}
        popup = null;
        super.onDestroy();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Log.i(TAG, "onStartCommand preview=" + (intent != null && intent.getBooleanExtra("preview", false)));
        if (intent != null && intent.getBooleanExtra("preview", false)) {
            h.postDelayed(new Runnable() { @Override public void run() { show(null); } }, 200);
        }
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
