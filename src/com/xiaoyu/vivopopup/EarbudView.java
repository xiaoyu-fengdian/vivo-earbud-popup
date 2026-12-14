package com.xiaoyu.vivopopup;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** 仿 vivo 耳机连接卡片：白底圆角 + 耳机图形 + 名称 + 双耳电量 */
public class EarbudView extends View {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private String name = "vivo TWS 4";
    private int batL = 86, batR = 84;

    public EarbudView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    public void setDevice(String n, int l, int rr) {
        name = n; batL = l; batR = rr; invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        float cx = w / 2f;

        // ── 卡片 ──
        float cw = w * 0.82f, ch = h * 0.66f;
        float cl = cx - cw / 2, ct = h * 0.16f;
        r.set(cl, ct, cl + cw, ct + ch);
        p.setShadowLayer(h * 0.05f, 0, h * 0.02f, 0x2E000000);
        p.setColor(0xFFFDFDFD);
        c.drawRoundRect(r, ch * 0.22f, ch * 0.22f, p);
        p.clearShadowLayer();

        // ── 左侧耳机图形区 ──
        float icx = cl + cw * 0.20f, icy = ct + ch * 0.5f;
        drawBuds(c, icx, icy, ch * 0.30f);

        // ── 右侧文字 ──
        float tx = cl + cw * 0.38f;
        p.setColor(0xFF111111);
        p.setTextSize(ch * 0.155f);
        p.setFakeBoldText(true);
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText(name, tx, ct + ch * 0.34f, p);

        p.setFakeBoldText(false);
        p.setTextSize(ch * 0.105f);
        p.setColor(0xFF8A8F99);
        c.drawText("已连接", tx, ct + ch * 0.50f, p);

        // ── 电量条 ──
        float bw = cw * 0.30f, bh = ch * 0.055f;
        float by = ct + ch * 0.66f;
        drawBattery(c, tx, by, bw, bh, batL);
        drawBattery(c, tx + bw + cw * 0.055f, by, bw, bh, batR);

        p.setTextSize(ch * 0.085f);
        p.setColor(0xFFB0B4BB);
        c.drawText("L", tx - ch * 0.075f, by + bh * 0.92f, p);
        c.drawText("R", tx + bw + cw * 0.055f - ch * 0.075f, by + bh * 0.92f, p);
    }

    private void drawBattery(Canvas c, float x, float y, float w, float h, int pct) {
        r.set(x, y, x + w, y + h);
        p.setColor(0xFFE8EAEE);
        c.drawRoundRect(r, h / 2, h / 2, p);
        r.set(x, y, x + w * (pct / 100f), y + h);
        p.setColor(pct < 20 ? 0xFFE5484D : 0xFF1A1A1A);
        c.drawRoundRect(r, h / 2, h / 2, p);
    }

    /** 两只耳机 + 充电盒的极简线稿 */
    private void drawBuds(Canvas c, float cx, float cy, float s) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.10f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xFF1A1A1A);

        // 左右耳塞：椭圆头 + 短柄
        for (int i = -1; i <= 1; i += 2) {
            float bx = cx + i * s * 0.62f;
            r.set(bx - s * 0.30f, cy - s * 0.30f, bx + s * 0.30f, cy + s * 0.30f);
            c.drawOval(r, p);
            c.drawLine(bx + i * s * 0.02f, cy + s * 0.26f,
                       bx + i * s * 0.02f, cy + s * 0.92f, p);
        }

        // 中间充电盒轮廓
        p.setStrokeWidth(s * 0.08f);
        p.setColor(0xFFD8DBE0);
        path.reset();
        r.set(cx - s * 0.30f, cy - s * 0.55f, cx + s * 0.30f, cy + s * 0.55f);
        c.drawRoundRect(r, s * 0.22f, s * 0.22f, p);
        p.setStyle(Paint.Style.FILL);
    }
}
