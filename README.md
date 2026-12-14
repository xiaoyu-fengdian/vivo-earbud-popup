# vivo 耳机弹窗

**不用 root，给任何安卓手机加一个 vivo 风格的耳机连接弹窗。**

耳机连上手机，屏幕上方弹出一张 vivo 风格的连接卡片。25KB 纯原生 App，零第三方依赖，Android 8.0 → 17。

[![Release](https://img.shields.io/github/v/release/xiaoyu-fengdian/vivo-earbud-popup?color=green)](https://github.com/xiaoyu-fengdian/vivo-earbud-popup/releases/latest)
[![License](https://img.shields.io/github/license/xiaoyu-fengdian/vivo-earbud-popup)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B_(API%2026)-3DDC84?logo=android&logoColor=white)](#)
[![Size](https://img.shields.io/badge/APK-25KB-blue)](#)

![弹窗动图](assets/demo.gif)

![弹窗效果](assets/screenshot-v1.0.jpg)

## 下载

**[⬇ 下载 v1.0 APK](https://github.com/xiaoyu-fengdian/vivo-earbud-popup/releases/download/v1.0/vivo-earbud-popup-1.0.apk)**

25KB · Android 8.0+ · MIT 开源

## 功能

- 任意蓝牙耳机连上就弹（荣耀、OPPO、AirPods……）
- 弹窗名可在 App 内自定义，默认 `vivo TWS 4`，清空恢复默认
- 弹窗图片可在 App 内自定义：选一张本地图片当卡片背景，名称/电量文字仍然显示在上面
- 电量：连上后走蓝牙标准 Battery Service 读一次真实值，读不到显示默认值
- 连上即弹，3.6 秒后自动淡出
- **不用 root、不修改系统、不伪造蓝牙广播**
- 可在 App 内随时「预览一下效果」

## 使用方法

1. 安装 `app-release.apk`（Android 8.0+）
2. 打开「vivo 耳机弹窗」，按顺序做完：
   - ① 授予悬浮窗权限
   - ② 授予「附近的设备」权限
   - ③ 点「开启弹窗」
3. 在输入框里填想显示的耳机名称 → 「保存名称」
4. 想换弹窗图片：点「选择弹窗图片」选一张图（可选），「恢复默认样式」还原
5. 连接耳机，弹窗自动出现

> **vivo / iQOO 手机重要提示**：系统默认会冻结后台应用。
> 到 **设置 → 电池 → 后台耗电管理 → vivo 耳机弹窗 → 改成「允许后台耗电」**，否则切到后台后轮询会停。
> 这一步不做的话，只有 App 在前台时才会弹。

## 常见问题

**Q：切到后台就不弹了？**
vivo / iQOO 需要在「设置 → 电池 → 后台耗电管理」里把这个 App 改成「允许后台耗电」。

**Q：这是系统原生弹窗吗？**
不是，是 App 自己画的悬浮窗。想不 root、不改系统做到这一步，这是唯一可行方式。

**Q：电量准吗？**
走标准 Battery Service（0x180F / 0x2A19）；很多 TWS 用私有协议报左右耳电量，读不到就显示默认 86/84。

**Q：装了没反应？**
先确认悬浮窗权限和「附近的设备」权限都给了、点过「开启弹窗」，再看上面那条后台耗电设置。

## 原理

- `PopupService` 是前台服务，每 2 秒轮询一次已配对蓝牙设备的连接状态（`BluetoothDevice.isConnected()` 反射调用）
- 同时也监听 `ACL_CONNECTED` / A2DP / HEADSET 广播做双保险
- 检测到新连接 → `WindowManager.addView` 挂一个 `TYPE_APPLICATION_OVERLAY` 的悬浮窗
- `EarbudView` 用 Canvas 手绘卡片：白色圆角、双耳电量条、耳机线稿；有自定义图片时图片按圆角裁剪铺满卡片，文字加阴影画在图片上面
- 电量：`PopupService.readBattery()` 用 `BluetoothGatt` 连接设备，发现 Battery Service（0x180F）后读 Battery Level（0x2A19），读到就刷新卡片，读不到保持默认 86/84
- 一次连接会触发多个广播，用 `popup != null` 防抖

## 构建

不依赖 Gradle，直接调用 Android SDK 命令行工具：

```bash
export ANDROID_SDK_ROOT=/path/to/Android/Sdk   # 或自己改 build.sh 里的路径
# 需要：platforms/android-30/android.jar、build-tools 里的 aapt、lib/d8.jar、lib/apksigner.jar
./build.sh
```

需要 JDK 17+。生成的 `final.apk` 是自签名 Debug 签名，正式发布请换自己的 keystore。

## 目录

```
src/com/xiaoyu/vivopopup/MainActivity.java   界面、权限引导、名称/图片设置
src/com/xiaoyu/vivopopup/PopupService.java   前台服务、广播 + 轮询、GATT 电量、悬浮窗
src/com/xiaoyu/vivopopup/EarbudView.java     弹窗卡片绘制（默认样式 + 自定义图片）
AndroidManifest.xml                          权限与组件声明
build.sh / pack.py                           命令行构建脚本
```

## 已知限制

- 是**应用自绘窗口**，不是系统原生弹窗；系统级样式会略有出入
- 连接**任何**蓝牙耳机都会弹
- 每次连接触发一次，不会重复弹
- 部分国产 ROM 需要手动允许后台耗电
- 电量只读标准 Battery Service（0x180F/0x2A19）；很多 TWS 用私有协议报左右耳电量，这种读不到，会显示默认的 86/84
- 自定义图片会覆盖整个卡片区域，图片本来就带文字的会叠字

## 声明

仅供学习与个人使用，与 vivo 官方无关。vivo 为维沃移动通信的商标。
