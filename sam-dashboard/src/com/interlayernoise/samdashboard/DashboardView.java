package com.interlayernoise.samdashboard;

import java.util.Calendar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/**
 * Draws the approved portrait v6 dashboard (758x1024 design grid) on a custom
 * Canvas. All coordinates below are the exact pixel grid of
 * docs/preview-portrait-v6.png; the whole canvas is scaled uniformly to the
 * device's actual screen size (centred, symmetric margins).
 */
public class DashboardView extends View {

    public interface Listener {
        void onRefreshTap();

        void onTitleTap();
    }

    // ---- virtual design grid (758 x 1024, portrait v6) ------------------
    private static final float VW = 758f;
    private static final float VH = 1024f;
    private static final float OUT_L = 14f;
    private static final float OUT_R = 744f;
    private static final float LEFT_X = 34f;
    private static final float RIGHT_X = 724f;

    // ---- header button + v1.7 battery widget (v1.8: ~70% compact size,
    // v1.9: crisp integer pixel-aligned e-ink drawing) ---------------------
    private static final float BTN_W = 110f;          // 새로고침 button (RIGHT_X-110 .. RIGHT_X)
    private static final float BATT_GAP_BTN = 14f;    // battery percentage -> 새로고침 button
    private static final int BATT_W = 36;             // battery body outer width (v1.8, was 52)
    private static final int BATT_H = 20;             // battery body outer height (v1.8, was 30)
    private static final int BATT_NUB_W = 3;          // terminal nub width (v1.9, was 4)
    private static final int BATT_NUB_H = 8;          // terminal nub height (v1.9, was 9)
    private static final int BATT_TEXT_GAP = 6;       // nub -> "84%" (v1.8, was 8)
    private static final float BATT_TEXT_SIZE = 16f;  // "84%" text size (v1.8, was 22)
    private static final int BATT_CY = 60;            // centred on the button (34..86)
    private static final int BATT_STROKE = 2;         // body outline stroke (v1.8, was 2.5)
    private static final int BATT_INSET = 4;          // inner fill inset: 2px stroke + 2px gap (v1.9, was 3.5)
    private static final int BATT_FILL_W = 28;        // max inner fill width  (36 - 2*4)
    private static final int BATT_FILL_H = 12;        // inner fill height      (20 - 2*4)
    private static final int BATT_BOLT_W = 9;         // charging bolt width, left of body (v1.9)
    private static final int BATT_BOLT_H = 14;        // charging bolt height (v1.9)
    private static final int BATT_BOLT_GAP = 5;       // bolt -> battery body gap (v1.9)
    private static final float L_COL_L = 34f;
    private static final float L_COL_R = 371f;
    private static final float R_COL_L = 387f;
    private static final float R_COL_R = 724f;
    private static final float[] F4_L = new float[] {34f, 209f, 387f, 562f};
    private static final float[] F4_R = new float[] {196f, 371f, 549f, 724f};

    // ---- palette (E-Ink friendly) ---------------------------------------
    private static final int BG = 0xFFF4F3EF;
    private static final int INK = 0xFF121212;
    private static final int MID = 0xFF555555;
    private static final int LIGHT_BOX = 0xFFE8E7E2;
    private static final int LINE = 0xFF1E1E1E;
    private static final int THIN = 0xFF9B9B9B;

    private final Paint fill = new Paint();
    private final Paint stroke = new Paint();
    private final Paint text = new Paint();
    private final RectF rect = new RectF();
    private final Path path = new Path();

    private DashboardData data = new DashboardData();
    private String statusSuffix = "";
    private Listener listener;

    private float scale = 1f;
    private float offX;
    private float offY;

    public DashboardView(Context context) {
        super(context);
        fill.setStyle(Paint.Style.FILL);
        fill.setAntiAlias(true);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setAntiAlias(true);
        stroke.setStrokeCap(Paint.Cap.BUTT);
        text.setAntiAlias(true);
        text.setTypeface(Typeface.DEFAULT);
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    public void setDashboardData(DashboardData d) {
        this.data = d == null ? new DashboardData() : d;
        invalidate();
    }

    public void setStatusSuffix(String suffix) {
        this.statusSuffix = suffix == null ? "" : suffix;
        invalidate();
    }

    // ------------------------------------------------------------ drawing

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        scale = Math.min(w / VW, h / VH);
        offX = (w - VW * scale) / 2f;
        offY = (h - VH * scale) / 2f;

        canvas.drawColor(BG);
        canvas.save();
        canvas.translate(offX, offY);
        canvas.scale(scale, scale);
        drawDashboard(canvas);
        canvas.restore();
    }

    private void drawDashboard(Canvas canvas) {
        // outer border 14..744 x 14..1010, 3px
        strokeRect(canvas, OUT_L, 14f, OUT_R, 1010f, 3f, LINE);

        // ---------------- header ----------------
        hLine(canvas, OUT_L, 108f, OUT_R, 108f, 3f, LINE);
        Calendar cal = Calendar.getInstance();
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH) + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int dow = cal.get(Calendar.DAY_OF_WEEK) - 1;

        drawLeft(canvas, LEFT_X, 24f, data.dateLine(year, month, day, dow), 34f, INK, true);
        // v1.5: subtitle ends with "· 30분 주기 갱신". v1.7: its width guard now
        // stops at the battery widget's left edge rather than the 새로고침 button,
        // so the subtitle can never run into the battery. v1.9: every battery
        // coordinate is snapped to whole pixels (Math.round) so edges land
        // exactly on the 758x1024 e-ink grid; when charging, the lightning bolt
        // sits 5px to the LEFT of the body, so it sets the widget's left edge.
        String battLabel = data.batteryText();
        int battTextW = Math.round(textWidth(battLabel, BATT_TEXT_SIZE, true));
        int battRight = Math.round(RIGHT_X - BTN_W - BATT_GAP_BTN);  // 600
        int battNubR = battRight - battTextW - BATT_TEXT_GAP;
        int battBodyR = battNubR - BATT_NUB_W;
        int battBodyL = battBodyR - BATT_W;
        int battBoltL = battBodyL - BATT_BOLT_GAP - BATT_BOLT_W;
        int widgetLeft = data.batteryCharging ? battBoltL : battBodyL;
        String subtitle = data.subtitle(statusSuffix);
        float subtitleSize = 18f;
        float subtitleMaxW = (widgetLeft - 8) - (LEFT_X + 2f);
        float subtitleW = textWidth(subtitle, subtitleSize, false);
        if (subtitleW > subtitleMaxW) {
            subtitleSize = Math.max(12f, subtitleSize * subtitleMaxW / subtitleW);
        }
        drawLeft(canvas, LEFT_X + 2f, 68f, subtitle, subtitleSize, MID, false);
        rrect(canvas, RIGHT_X - BTN_W, 34f, RIGHT_X, 86f, 8f, INK, 0, 0f);
        drawCenter(canvas, RIGHT_X - BTN_W / 2f, 46f, "새로고침", 21f, BG, false);
        drawBattery(canvas, battBodyL, battBodyR, battRight,
                data.batteryPercent, data.batteryCharging);

        // ---------------- weather ----------------
        drawLeft(canvas, LEFT_X, 122f, data.tempText(), 64f, INK, true);
        drawWeatherIcon(canvas, 278f, 162f, data.hasWeather ? data.weatherCode : 0);
        drawLeft(canvas, 314f, 134f, data.skyText(), 26f, INK, true);
        drawLeft(canvas, 314f, 172f, data.humidityText(), 16f, MID, false);
        drawLeft(canvas, LEFT_X + 2f, 206f, data.minMaxText(), 20f, INK, false);

        drawAirBox(canvas, 124f, "PM10 미세", data.pmText(data.pm10), data.gradeText(data.grade10));
        drawAirBox(canvas, 184f, "PM2.5 초미세", data.pmText(data.pm25), data.gradeText(data.grade25));

        // ---------------- 4-day forecast ----------------
        for (int i = 0; i < 4; i++) {
            float bx1 = F4_L[i];
            float bx2 = F4_R[i];
            strokeRrect(canvas, bx1, 250f, bx2, 308f, 7f, THIN, 2f);
            if (i < data.forecastCount) {
                drawLeft(canvas, bx1 + 12f, 257f, data.fcDate[i], 14f, INK, true);
                drawRight(canvas, bx2 - 12f, 257f, data.fcSky[i], 14f, MID, false);
                drawLeft(canvas, bx1 + 12f, 279f,
                        "최저 " + data.fcMin[i] + "° / 최고 " + data.fcMax[i] + "°", 14f, INK, false);
            } else {
                drawLeft(canvas, bx1 + 12f, 257f, "—", 14f, INK, true);
            }
        }

        // ---------------- FX 4 ----------------
        hLine(canvas, OUT_L, 332f, OUT_R, 332f, 2f, LINE);
        drawLeft(canvas, LEFT_X, 348f, "환율 4종 (전일 대비)", 20f, MID, false);
        float y = 384f;
        String[] fxLabels = new String[] {"USD / KRW", "GBP / KRW", "GBP / USD", "JPY / KRW (100엔)"};
        String[] fxValues = new String[] {data.fxUsdText(), data.fxGbpKrwText(), data.fxGbpUsdText(), data.fxJpyText()};
        double[] fxChg = new double[] {data.usdChg, data.gbpKrwChg, data.gbpUsdChg, data.jpyChg};
        for (int i = 0; i < 4; i++) {
            if (i == 0) {
                hLine(canvas, LEFT_X, y, RIGHT_X, y, 2f, LINE);
            } else {
                hLine(canvas, LEFT_X, y, RIGHT_X, y, 1f, THIN);
            }
            drawLeft(canvas, LEFT_X + 4f, y + 11f, fxLabels[i], 21f, INK, false);
            drawRight(canvas, RIGHT_X - 108f, y + 8f, fxValues[i], 24f, INK, true);
            drawPctBadge(canvas, RIGHT_X, y + 9f, DashboardData.pctText(fxChg[i]));
            y += 48f;
        }
        hLine(canvas, LEFT_X, y, RIGHT_X, y, 2f, LINE);

        // ---------------- stock indices ----------------
        drawLeft(canvas, LEFT_X, 594f, "국장 · 미장 대표 지수", 20f, MID, false);
        drawMetricCard(canvas, L_COL_L, L_COL_R, 628f, LIGHT_BOX, "코스피 (KR)",
                data.kospiText(), DashboardData.pctText(data.kospiChg));
        drawMetricCard(canvas, R_COL_L, R_COL_R, 628f, BG, "S&P 500 (US)",
                data.sp500Text(), DashboardData.pctText(data.sp500Chg));

        // ---------------- bitcoin + fear & greed ----------------
        hLine(canvas, OUT_L, 728f, OUT_R, 728f, 2f, LINE);
        drawLeft(canvas, LEFT_X, 742f, "비트코인 시세 (24h 대비)", 20f, MID, false);
        String kimpStr = data.kimpText();
        float kw = textWidth(kimpStr, 16f, false);
        rrect(canvas, RIGHT_X - kw - 20f, 738f, RIGHT_X, 768f, 5f, LIGHT_BOX, LINE, 1f);
        drawLeft(canvas, RIGHT_X - kw - 10f, 743f, kimpStr, 16f, INK, false);

        drawMetricCard(canvas, L_COL_L, L_COL_R, 778f, LIGHT_BOX, "업비트 BTC / KRW",
                data.upbitText(), DashboardData.pctText(data.upbitChg));
        drawMetricCard(canvas, R_COL_L, R_COL_R, 778f, BG, "바이낸스 BTC / USDT",
                data.binanceText(), DashboardData.pctText(data.binanceChg));

        // fear & greed box 34..724 x 872..916
        rrect(canvas, LEFT_X, 872f, RIGHT_X, 916f, 7f, LIGHT_BOX, LINE, 2f);
        drawLeft(canvas, LEFT_X + 14f, 882f, "크립토 공포·탐욕 (0~100) :", 16f, MID, false);
        drawLeft(canvas, 256f, 879f, data.fngNowText(), 20f, INK, true);
        drawRight(canvas, 480f, 883f, data.fngYesterdayText(), 15f, MID, false);

        float gx1 = 500f;
        float gy1 = 881f;
        float gx2 = RIGHT_X - 16f;
        float gy2 = 897f;
        strokeRrect(canvas, gx1, gy1, gx2, gy2, 4f, LINE, 2f);
        float midX = (gx1 + gx2) / 2f;
        vLine(canvas, midX, gy1 - 2f, gy2 + 2f, 1f, THIN);
        if (data.hasFng) {
            float fillX = gx1 + (data.fngNow / 100f) * (gx2 - gx1);
            if (fillX < gx1 + 10f) {
                fillX = gx1 + 10f;
            }
            if (fillX > gx2 - 3f) {
                fillX = gx2 - 3f;
            }
            rrect(canvas, gx1 + 2f, gy1 + 2f, fillX, gy2 - 2f, 2f, INK, 0, 0f);
        }
        drawLeft(canvas, gx1, 898f, "0", 11f, MID, false);
        drawCenter(canvas, midX, 898f, "50", 11f, MID, false);
        drawRight(canvas, gx2, 898f, "100", 11f, MID, false);

        // ---------------- footer: 500-day rule (no shading) ----------------
        hLine(canvas, OUT_L, 932f, OUT_R, 932f, 2f, LINE);
        int days = DashboardData.daysSinceBase(year, month, day);
        drawLeft(canvas, LEFT_X, 944f, data.baseLineText(days), 18f, INK, true);
        drawLeft(canvas, LEFT_X, 974f, DashboardData.FOOTER_NOTE, 16f, MID, false);
        drawRight(canvas, RIGHT_X, 942f, data.basePctText(), 38f, INK, true);
        drawRight(canvas, RIGHT_X, 984f, data.baseSubText(), 14f, MID, false);
    }

    /**
     * v1.7: crisp e-ink battery icon + percentage right-aligned to {@code right}
     * and vertically centred on the 새로고침 button (y 34..86 -> centre 60).
     * v1.8: shrunk to ~70% so it sits sleek next to 새로고침 -- body 36x20.
     * v1.9: every coordinate is an integer on the 758x1024 grid so no edge is
     * smeared across a half pixel on e-ink. Body 36x20 with a 2px stroke drawn
     * inside the outer box (sharp corners, no anti-aliased fringe), terminal nub
     * 3x8 snug on the right edge, inner fill a flat rectangle inset 4px
     * (2px stroke + 2px white gap -> 28x12 max, width = round(28 * pct / 100),
     * min 2px), "84%" 16px bold with a 6px gap from the nub and right edge at
     * x=600. While charging, a 9x14 solid bolt sits OUTSIDE to the LEFT of the
     * body (5px gap), vertically centred on y=60, so it never overlaps the fill
     * at any percentage.
     */
    private void drawBattery(Canvas canvas, int bodyL, int bodyR, int right,
                             int percent, boolean charging) {
        int cy = BATT_CY;
        int top = cy - BATT_H / 2;
        int bottom = top + BATT_H;

        // percentage text: right-aligned to `right`, integer baseline, centred on BATT_CY
        String label = percent >= 0 ? Math.min(percent, 100) + "%" : "—%";
        prepareText(BATT_TEXT_SIZE, INK, true);
        Paint.FontMetrics fm = text.getFontMetrics();
        float baseline = Math.round(cy - (fm.ascent + fm.descent) / 2f);
        float labelW = Math.round(text.measureText(label));
        canvas.drawText(label, Math.round(right - labelW), baseline, text);

        // body outline: 2px stroke centred on integer lines inset 1px from the
        // 36x20 outer box -> ink covers exactly columns [bodyL, bodyL+1] .. [bodyR-2, bodyR-1]
        rect.set(bodyL + BATT_STROKE / 2f, top + BATT_STROKE / 2f,
                bodyR - BATT_STROKE / 2f, bottom - BATT_STROKE / 2f);
        stroke.setColor(INK);
        stroke.setStrokeWidth(BATT_STROKE);
        canvas.drawRect(rect, stroke);

        // terminal nub 3x8, snug against the right outer edge, centred on BATT_CY
        rect.set(bodyR, cy - BATT_NUB_H / 2, bodyR + BATT_NUB_W, cy - BATT_NUB_H / 2 + BATT_NUB_H);
        fill.setColor(INK);
        canvas.drawRect(rect, fill);

        // inner fill bar: flat crisp rectangle inset 4px (28x12 max), integer width
        int inL = bodyL + BATT_INSET;
        int inT = top + BATT_INSET;
        int inB = bottom - BATT_INSET;
        if (percent > 0) {
            int w = Math.round(BATT_FILL_W * Math.min(percent, 100) / 100f);
            if (w < 2) {
                w = 2;
            }
            if (w > BATT_FILL_W) {
                w = BATT_FILL_W;
            }
            rect.set(inL, inT, inL + w, inB);
            fill.setColor(INK);
            canvas.drawRect(rect, fill);
        }

        if (charging) {
            int bx = bodyL - BATT_BOLT_GAP - BATT_BOLT_W;
            int by = cy - BATT_BOLT_H / 2;
            buildBoltPath(bx, by);
            fill.setColor(INK);
            fill.setAntiAlias(false); // crisp 1-bit edges on e-ink, no grey fringe
            canvas.drawPath(path, fill);
            fill.setAntiAlias(true);
        }
    }

    /**
     * v1.9: 9x14 lightning bolt on integer coordinates, (bx,by) = top-left of
     * its bounding box. Drawn left of the battery body, never over the fill.
     */
    private void buildBoltPath(int bx, int by) {
        path.reset();
        path.moveTo(bx + 6, by);
        path.lineTo(bx, by + 8);
        path.lineTo(bx + 4, by + 8);
        path.lineTo(bx + 3, by + 14);
        path.lineTo(bx + 9, by + 6);
        path.lineTo(bx + 5, by + 6);
        path.close();
    }

    private void drawAirBox(Canvas canvas, float by, String label, String value, String grade) {
        rrect(canvas, 498f, by, RIGHT_X, by + 52f, 7f, LIGHT_BOX, LINE, 2f);
        drawLeft(canvas, 512f, by + 6f, label, 13f, MID, false);
        drawLeft(canvas, 512f, by + 22f, value, 22f, INK, true);
        float vw = textWidth(value, 22f, true);
        float unitX = 512f + Math.max(24f, vw) + 6f;
        if (unitX > 588f) {
            unitX = 588f;
        }
        drawLeft(canvas, unitX, by + 26f, "µg/m³", 13f, MID, false);

        rrect(canvas, RIGHT_X - 76f, by + 11f, RIGHT_X - 12f, by + 41f, 5f, INK, 0, 0f);
        float gs = 16f;
        float gw = textWidth(grade, gs, false);
        if (gw > 54f) {
            gs = gs * 54f / gw;
        }
        drawCenter(canvas, RIGHT_X - 44f, by + 15f, grade, gs, BG, false);
    }

    private void drawPctBadge(Canvas canvas, float right, float top, String pct) {
        boolean positive = pct.startsWith("+");
        rrect(canvas, right - 92f, top, right, top + 30f, 5f,
                positive ? INK : BG, LINE, 1f);
        drawRight(canvas, right - 10f, top + 3f, pct, 16f, positive ? BG : INK, true);
    }

    private void drawMetricCard(Canvas canvas, float x1, float x2, float by, int bg,
                                String name, String value, String pct) {
        rrect(canvas, x1, by, x2, by + 82f, 8f, bg, LINE, 2f);
        drawLeft(canvas, x1 + 16f, by + 12f, name, 16f, MID, false);
        drawRight(canvas, x2 - 16f, by + 9f, pct, 21f, INK, true);
        drawLeft(canvas, x1 + 16f, by + 38f, value, 29f, INK, true);
    }

    // ------------------------------------------------------- weather icon

    private void drawWeatherIcon(Canvas canvas, float cx, float cy, int code) {
        boolean rain = (code >= 51 && code <= 67) || (code >= 80 && code <= 82);
        boolean snow = (code >= 71 && code <= 77) || code == 85 || code == 86;
        boolean thunder = code >= 95;
        boolean cloudy = code == 2 || code == 3 || code == 45 || code == 48;

        if (rain || snow || thunder || cloudy) {
            if (code == 2) {
                drawSun(canvas, cx - 9f, cy - 8f, 9f);
            }
            drawCloud(canvas, cx, cy - 2f);
            if (rain) {
                stroke.setColor(INK);
                stroke.setStrokeWidth(3f);
                for (int i = 0; i < 3; i++) {
                    canvas.drawLine(cx - 10f + i * 10f, cy + 12f, cx - 14f + i * 10f, cy + 22f, stroke);
                }
            } else if (snow) {
                fill.setColor(INK);
                for (int i = 0; i < 3; i++) {
                    canvas.drawCircle(cx - 10f + i * 10f, cy + 17f, 2.5f, fill);
                }
            } else if (thunder) {
                fill.setColor(INK);
                path.reset();
                path.moveTo(cx + 1f, cy + 8f);
                path.lineTo(cx - 6f, cy + 20f);
                path.lineTo(cx, cy + 20f);
                path.lineTo(cx - 4f, cy + 30f);
                path.lineTo(cx + 8f, cy + 16f);
                path.lineTo(cx + 1f, cy + 16f);
                path.close();
                canvas.drawPath(path, fill);
            }
        } else {
            drawSun(canvas, cx, cy, 14f);
        }
    }

    private void drawSun(Canvas canvas, float cx, float cy, float r) {
        fill.setColor(INK);
        canvas.drawCircle(cx, cy, r, fill);
        stroke.setColor(INK);
        stroke.setStrokeWidth(3f);
        for (int ang = 0; ang < 360; ang += 45) {
            double rad = Math.toRadians(ang);
            float cos = (float) Math.cos(rad);
            float sin = (float) Math.sin(rad);
            canvas.drawLine(cx + cos * (r + 5f), cy + sin * (r + 5f),
                    cx + cos * (r + 11f), cy + sin * (r + 11f), stroke);
        }
    }

    private void drawCloud(Canvas canvas, float cx, float cy) {
        fill.setColor(INK);
        canvas.drawCircle(cx - 10f, cy + 1f, 9f, fill);
        canvas.drawCircle(cx + 1f, cy - 5f, 11f, fill);
        canvas.drawCircle(cx + 12f, cy + 1f, 9f, fill);
        rect.set(cx - 11f, cy - 1f, cx + 13f, cy + 10f);
        canvas.drawRect(rect, fill);
    }

    // --------------------------------------------------------- primitives

    private float textWidth(String s, float size, boolean bold) {
        text.setTextSize(size);
        text.setFakeBoldText(bold);
        text.setTypeface(Typeface.DEFAULT);
        return text.measureText(s);
    }

    private void prepareText(float size, int color, boolean bold) {
        text.setTextSize(size);
        text.setColor(color);
        text.setFakeBoldText(bold);
        text.setTypeface(Typeface.DEFAULT);
    }

    /** yTop is the ascender line, like PIL's ImageDraw default anchor: baseline = yTop + size. */
    private void drawLeft(Canvas canvas, float x, float yTop, String s, float size, int color, boolean bold) {
        prepareText(size, color, bold);
        canvas.drawText(s, x, yTop + size, text);
    }

    private void drawRight(Canvas canvas, float right, float yTop, String s, float size, int color, boolean bold) {
        prepareText(size, color, bold);
        canvas.drawText(s, right - text.measureText(s), yTop + size, text);
    }

    private void drawCenter(Canvas canvas, float cx, float yTop, String s, float size, int color, boolean bold) {
        prepareText(size, color, bold);
        canvas.drawText(s, cx - text.measureText(s) / 2f, yTop + size, text);
    }

    private void hLine(Canvas canvas, float x1, float y1, float x2, float y2, float w, int color) {
        stroke.setColor(color);
        stroke.setStrokeWidth(w);
        canvas.drawLine(x1, y1, x2, y2, stroke);
    }

    private void vLine(Canvas canvas, float x, float y1, float y2, float w, int color) {
        stroke.setColor(color);
        stroke.setStrokeWidth(w);
        canvas.drawLine(x, y1, x, y2, stroke);
    }

    /** Stroke rectangle whose ink stays inside [l,t,r,b] (like PIL's outline). */
    private void strokeRect(Canvas canvas, float l, float t, float r, float b, float w, int color) {
        rect.set(l + w / 2f, t + w / 2f, r - w / 2f, b - w / 2f);
        stroke.setColor(color);
        stroke.setStrokeWidth(w);
        canvas.drawRect(rect, stroke);
    }

    private void strokeRrect(Canvas canvas, float l, float t, float r, float b, float radius,
                             int color, float w) {
        rect.set(l + w / 2f, t + w / 2f, r - w / 2f, b - w / 2f);
        stroke.setColor(color);
        stroke.setStrokeWidth(w);
        canvas.drawRoundRect(rect, Math.max(0f, radius - w / 2f), Math.max(0f, radius - w / 2f), stroke);
    }

    /**
     * Rounded rectangle: optional fill plus an inner border ring that stays
     * inside [l,t,r,b].
     */
    private void rrect(Canvas canvas, float l, float t, float r, float b, float radius,
                       int fillColor, int borderColor, float borderW) {
        if (fillColor != 0) {
            rect.set(l, t, r, b);
            fill.setColor(fillColor);
            canvas.drawRoundRect(rect, radius, radius, fill);
        }
        if (borderColor != 0 && borderW > 0f) {
            rect.set(l + borderW / 2f, t + borderW / 2f, r - borderW / 2f, b - borderW / 2f);
            stroke.setColor(borderColor);
            stroke.setStrokeWidth(borderW);
            float rr = Math.max(0f, radius - borderW / 2f);
            canvas.drawRoundRect(rect, rr, rr, stroke);
        }
    }

    // ------------------------------------------------------------- touch

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP) {
            float vx = (event.getX() - offX) / scale;
            float vy = (event.getY() - offY) / scale;
            if (vx >= RIGHT_X - 110f && vx <= RIGHT_X && vy >= 34f && vy <= 86f) {
                if (listener != null) {
                    listener.onRefreshTap();
                }
                return true;
            }
            if (vx >= OUT_L && vx <= 480f && vy >= 14f && vy <= 108f) {
                if (listener != null) {
                    listener.onTitleTap();
                }
                return true;
            }
        }
        return true;
    }
}
