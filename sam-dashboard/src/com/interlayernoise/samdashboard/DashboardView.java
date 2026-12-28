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
 * v2.1 aligned landscape dashboard (1024x758 design grid, portrait 758x1024 retired).
 *
 * Left column  (non-investing): weather, fine dust, 4-day forecast, 4 FX rates
 * Right column (investing):     KOSPI / S&P 500, Upbit + Binance BTC, kimchi
 *                               premium, crypto fear & greed, 500-day rule
 *
 * v2.1: both columns share one horizontal grid, so every row title, content
 * band and section divider lines up left/right:
 *   Row 1 title y=132, content 158..248 (90px), divider 265.5
 *   Row 2 title y=281, content 309..399 (90px), divider 415.5
 *   Row 3 title y=431, content 457..533 (76px), divider 549.5
 *   Row 4 title y=565, content 592..726 (134px, matches DIVIDER_B)
 *
 * All coordinates below are the exact pixel grid of
 * downloads/sam-dashboard-preview-v2.1-aligned.png (1024x758), produced by
 * tmp/sam-tools/render_v21_aligned_preview.py; the whole canvas is scaled
 * uniformly to the device's actual screen size (centred).
 */
public class DashboardView extends View {

    public interface Listener {
        void onRefreshTap();

        void onTitleTap();
    }

    // ---- virtual design grid (1024 x 758, landscape v2) ------------------
    private static final float VW = 1024f;
    private static final float VH = 758f;
    private static final float OUT_L = 16f;
    private static final float OUT_R = 1008f;
    private static final float OUT_T = 14f;
    private static final float OUT_B = 744f;
    private static final float HEAD_LINE_Y = 111f;
    private static final float DIVIDER_X = 486.5f;
    private static final float DIVIDER_T = 132f;
    private static final float DIVIDER_B = 726f;

    // left column (non-investing) 36..466, right column (investing) 506..988
    private static final float L_L = 36f;
    private static final float L_R = 466f;
    private static final float R_L = 506f;
    private static final float R_R = 988f;

    // ---- v2.1 shared horizontal grid (identical in both columns) --------
    private static final float ROW1_TITLE_Y = 132f;
    private static final float ROW1_TOP = 158f;
    private static final float ROW1_BOT = 248f;   // height 90
    private static final float DIV1_Y = 265.5f;

    private static final float ROW2_TITLE_Y = 281f;
    private static final float ROW2_TOP = 309f;
    private static final float ROW2_BOT = 399f;   // height 90 (same as row 1)
    private static final float DIV2_Y = 415.5f;

    private static final float ROW3_TITLE_Y = 431f;
    private static final float ROW3_TOP = 457f;
    private static final float ROW3_BOT = 533f;   // height 76
    private static final float DIV3_Y = 549.5f;

    private static final float ROW4_TITLE_Y = 565f;
    private static final float ROW4_TOP = 592f;
    private static final float ROW4_BOT = 726f;   // height 134 (matches DIVIDER_B)

    // ---- header button + v1.9 battery widget (v1.9 crisp pixel style) -----
    private static final float BTN_X1 = 878f;
    private static final float BTN_X2 = 988f;
    private static final float BTN_Y1 = 36f;
    private static final float BTN_Y2 = 86f;
    private static final float BTN_W = BTN_X2 - BTN_X1;   // 110
    private static final float BTN_TEXT_SIZE = 19f;
    private static final float BTN_TEXT_Y = 49f;
    private static final int BATT_GAP_BTN = 17;           // percentage -> 새로고침 button
    private static final int BATT_W = 36;              // battery body outer width
    private static final int BATT_H = 20;              // battery body outer height
    private static final int BATT_NUB_W = 3;           // terminal nub width (v1.9)
    private static final int BATT_NUB_H = 8;           // terminal nub height (v1.9)
    private static final int BATT_TEXT_GAP = 6;        // nub -> "84%"
    private static final float BATT_TEXT_SIZE = 16f;   // "84%" text size
    private static final int BATT_CY = 61;             // centre line of the header button
    private static final int BATT_STROKE = 2;          // body outline stroke
    private static final int BATT_INSET = 4;           // inner fill inset: 2px stroke + 2px gap
    private static final int BATT_FILL_W = 28;         // max inner fill width  (36 - 2*4)
    private static final int BATT_FILL_H = 12;         // inner fill height      (20 - 2*4)
    private static final int BATT_BOLT_W = 9;          // charging bolt width, left of body
    private static final int BATT_BOLT_H = 14;         // charging bolt height
    private static final int BATT_BOLT_GAP = 5;        // bolt -> battery body gap

    // ---- palette (E-Ink friendly) ---------------------------------------
    private static final int BG = 0xFFF4F3EF;
    private static final int INK = 0xFF121212;
    private static final int MID = 0xFF555555;
    private static final int LINE = 0xFF1E1E1E;
    private static final int THIN = 0xFF9B9B9B;
    private static final int HAIR = 0xFFC8C8C8;     // 1px section separators
    private static final int HAIR2 = 0xFFD7D7D7;    // 1px row lines
    private static final int DIVIDER = 0xFFA0A0A0;  // column divider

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
        // outer border 16..1008 x 14..744, 2px
        strokeRect(canvas, OUT_L, OUT_T, OUT_R, OUT_B, 2f, LINE);

        drawHeader(canvas);

        // column divider x=486, y 132..726
        vLine(canvas, DIVIDER_X, DIVIDER_T, DIVIDER_B, 1f, DIVIDER);

        drawLeftColumn(canvas);
        drawRightColumn(canvas);
    }

    // ------------------------------------------------------------- header

    private void drawHeader(Canvas canvas) {
        Calendar cal = Calendar.getInstance();
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH) + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int dow = cal.get(Calendar.DAY_OF_WEEK) - 1;

        drawLeft(canvas, 36f, 34f, data.dateLine(year, month, day, dow), 32f, INK, true);

        // v1.9 battery widget: every coordinate snapped to whole pixels; when
        // charging, the bolt sits 5px LEFT of the body and sets the widget edge.
        String battLabel = data.batteryText();
        int battTextW = Math.round(textWidth(battLabel, BATT_TEXT_SIZE, true));
        int battRight = Math.round(R_R - BTN_W - BATT_GAP_BTN);  // 861
        int battNubR = battRight - battTextW - BATT_TEXT_GAP;
        int battBodyR = battNubR - BATT_NUB_W;
        int battBodyL = battBodyR - BATT_W;
        int battBoltL = battBodyL - BATT_BOLT_GAP - BATT_BOLT_W;
        int widgetLeft = data.batteryCharging ? battBoltL : battBodyL;

        String subtitle = data.subtitle(statusSuffix);
        float subtitleSize = 16f;
        float subtitleMaxW = (widgetLeft - 8) - 36f;
        float subtitleW = textWidth(subtitle, subtitleSize, false);
        if (subtitleW > subtitleMaxW) {
            subtitleSize = Math.max(10f, subtitleSize * subtitleMaxW / subtitleW);
        }
        drawLeft(canvas, 36f, 78f, subtitle, subtitleSize, MID, false);

        rrect(canvas, BTN_X1, BTN_Y1, BTN_X2, BTN_Y2, 8f, INK, 0, 0f);
        drawCenter(canvas, (BTN_X1 + BTN_X2) / 2f, BTN_TEXT_Y, "새로고침", BTN_TEXT_SIZE, BG, false);
        drawBattery(canvas, battBodyL, battBodyR, battRight,
                data.batteryPercent, data.batteryCharging);

        // header separator
        hLine(canvas, 36f, HEAD_LINE_Y, 988f, HEAD_LINE_Y, 2f, LINE);
    }

    /**
     * v1.9 crisp e-ink battery icon: body 36x20 with a 2px stroke drawn inside
     * the outer box (sharp corners, no anti-aliased fringe), terminal nub 3x8
     * snug on the right edge, inner fill a flat rectangle inset 4px (28x12 max,
     * width = round(28 * pct / 100), min 2px), "84%" 16px bold 6px right of the
     * nub. While charging, a 9x14 solid bolt sits 5px LEFT of the body.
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

        // body outline: 2px stroke inside the 36x20 outer box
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

    /** v1.9: 9x14 lightning bolt on integer coordinates, (bx,by) = top-left. */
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

    // -------------------------------------------------------- left column

    private void drawLeftColumn(Canvas canvas) {
        // ---- Row 1: weather (content y 158..248) ----
        drawLeft(canvas, L_L, ROW1_TITLE_Y, "목동 날씨 · 오늘", 16f, MID, false);
        drawLeft(canvas, L_L, ROW1_TOP - 5f, data.tempText(), 60f, INK, false);
        drawWeatherIcon(canvas, 274f, 193f, data.hasWeather ? data.weatherCode : 0);
        drawLeft(canvas, 320f, 169f, data.skyText(), 26f, INK, true);
        drawLeft(canvas, 320f, 203f, data.humidityText(), 15f, MID, false);
        drawLeft(canvas, L_L, 229f, data.minMaxText(), 16f, INK, false);

        hLine(canvas, L_L, DIV1_Y, L_R, DIV1_Y, 1f, HAIR);

        // ---- Row 2: fine dust (content y 309..399) ----
        drawLeft(canvas, L_L, ROW2_TITLE_Y, "미세먼지 (목동)", 16f, MID, false);
        drawAirBox(canvas, L_L, 246f, ROW2_TOP, ROW2_BOT, "PM10 미세",
                data.pmText(data.pm10), data.gradeText(data.grade10));
        drawAirBox(canvas, 257f, 467f, ROW2_TOP, ROW2_BOT, "PM2.5 초미세",
                data.pmText(data.pm25), data.gradeText(data.grade25));

        hLine(canvas, L_L, DIV2_Y, L_R, DIV2_Y, 1f, HAIR);

        // ---- Row 3: 4-day forecast (content y 457..533) ----
        drawLeft(canvas, L_L, ROW3_TITLE_Y, "4일 예보", 16f, MID, false);
        for (int i = 0; i < 4; i++) {
            float bx1 = 36f + i * 110f;
            float bx2 = bx1 + 100f;
            strokeRrect(canvas, bx1, ROW3_TOP, bx2, ROW3_BOT, 6f, THIN, 1f);
            if (i < data.forecastCount) {
                drawLeft(canvas, bx1 + 10f, ROW3_TOP + 11f, data.fcDate[i], 14f, INK, false);
                drawLeft(canvas, bx1 + 10f, ROW3_TOP + 33f, data.fcSky[i], 14f, MID, false);
                drawLeft(canvas, bx1 + 10f, ROW3_TOP + 53f, data.fcRangeText(i), 13f, INK, false);
            } else {
                drawLeft(canvas, bx1 + 10f, ROW3_TOP + 11f, "—", 14f, INK, false);
            }
        }

        hLine(canvas, L_L, DIV3_Y, L_R, DIV3_Y, 1f, HAIR);

        // ---- Row 4: FX 4 (content y 592..726) ----
        drawLeft(canvas, L_L, ROW4_TITLE_Y, "환율 4종 (전일 대비)", 16f, MID, false);
        String[] fxLabels = new String[] {"USD / KRW", "GBP / KRW", "GBP / USD", "JPY / KRW (100엔)"};
        String[] fxValues = new String[] {data.fxUsdText(), data.fxGbpKrwText(), data.fxGbpUsdText(), data.fxJpyText()};
        double[] fxChg = new double[] {data.usdChg, data.gbpKrwChg, data.gbpUsdChg, data.jpyChg};
        for (int i = 0; i < 4; i++) {
            float rowTop = ROW4_TOP + i * 34f;
            if (i > 0) {
                hLine(canvas, L_L, rowTop - 1.5f, L_R, rowTop - 1.5f, 1f, HAIR2);
            }
            drawLeft(canvas, L_L, rowTop + 3f, fxLabels[i], 18f, INK, false);
            drawRight(canvas, 370f, rowTop + 1f, fxValues[i], 22f, INK, true);
            drawPctBadge(canvas, 384f, 467f, rowTop, DashboardData.pctText(fxChg[i]));
        }
    }

    private void drawAirBox(Canvas canvas, float x1, float x2, float y1, float y2,
                            String label, String value, String grade) {
        strokeRrect(canvas, x1, y1, x2, y2, 7f, LINE, 2f);
        float cy = (y1 + y2) / 2f;
        drawLeft(canvas, x1 + 12f, y1 + 17f, label, 13f, MID, false);
        float valueX = x1 + 12f;
        drawLeft(canvas, valueX, y1 + 41f, value, 26f, INK, true);
        float vw = textWidth(value, 26f, true);
        drawLeft(canvas, valueX + Math.round(vw) + 6f, y1 + 53f, "µg/m³", 12f, MID, false);

        // grade badge: 63x34 filled rounded box, vertically centred in the card
        float bx1 = x2 - 75f;
        float bx2 = x2 - 12f;
        float by1 = Math.round(cy - 17f);
        float by2 = Math.round(cy + 17f);
        rrect(canvas, bx1, by1, bx2, by2, 6f, INK, 0, 0f);
        drawCenter(canvas, (bx1 + bx2) / 2f, by1 + 6f, grade, 15f, BG, true);
    }

    /** FX row change badge: 83x31 rounded box, right edge at the column edge. */
    private void drawPctBadge(Canvas canvas, float x1, float x2, float top, String pct) {
        boolean positive = pct.startsWith("+");
        float cy = top + 31f;
        if (positive) {
            rrect(canvas, x1, top, x2, cy, 6f, INK, 0, 0f);
        } else {
            rrect(canvas, x1, top, x2, cy, 6f, 0, LINE, 1f);
        }
        drawCenter(canvas, (x1 + x2) / 2f, top + 5f, pct, 15f, positive ? BG : INK, true);
    }

    // ------------------------------------------------------- right column

    private void drawRightColumn(Canvas canvas) {
        // ---- Row 1: stock indices (content y 158..248) ----
        drawLeft(canvas, R_L, ROW1_TITLE_Y, "국장 · 미장 대표 지수", 16f, MID, false);
        drawMetricCard(canvas, R_L, 741f, ROW1_TOP, ROW1_BOT, 14f, 27f, 16f, 17f, "코스피 (KR)",
                data.kospiText(), DashboardData.pctText(data.kospiChg));
        drawMetricCard(canvas, 754f, 989f, ROW1_TOP, ROW1_BOT, 14f, 27f, 16f, 17f, "S&P 500 (US)",
                data.sp500Text(), DashboardData.pctText(data.sp500Chg));

        hLine(canvas, R_L, DIV1_Y, R_R, DIV1_Y, 1f, HAIR);

        // ---- Row 2: bitcoin (content y 309..399) ----
        drawLeft(canvas, R_L, ROW2_TITLE_Y, "비트코인 시세 (24h 대비)", 16f, MID, false);
        String kimpStr = data.kimpText();
        rrect(canvas, 876f, ROW2_TITLE_Y - 4f, 989f, ROW2_TITLE_Y + 22f, 5f, 0, LINE, 1f);
        drawCenter(canvas, 932.5f, ROW2_TITLE_Y, kimpStr, 14f, INK, false);
        drawMetricCard(canvas, R_L, 741f, ROW2_TOP, ROW2_BOT, 13f, 27f, 14f, 15f, "업비트 BTC/KRW",
                data.upbitText(), DashboardData.pctText(data.upbitChg));
        drawMetricCard(canvas, 754f, 989f, ROW2_TOP, ROW2_BOT, 13f, 27f, 14f, 15f, "바이낸스 BTC/USDT",
                data.binanceText(), DashboardData.pctText(data.binanceChg));

        hLine(canvas, R_L, DIV2_Y, R_R, DIV2_Y, 1f, HAIR);

        // ---- Row 3: crypto fear & greed (content y 457..533) ----
        drawLeft(canvas, R_L, ROW3_TITLE_Y, "크립토 공포 · 탐욕 (0~100)", 16f, MID, false);
        drawRight(canvas, R_R, ROW3_TITLE_Y, data.fngYesterdayText(), 16f, MID, false);
        rrect(canvas, R_L, ROW3_TOP, 989f, ROW3_BOT, 8f, 0, LINE, 2f);
        float cy3 = (ROW3_TOP + ROW3_BOT) / 2f;   // 495
        drawLeft(canvas, 524f, Math.round(cy3 - 25f), data.fngNowNumText(), 36f, INK, true);
        if (data.hasFng) {
            drawLeft(canvas, 580f, Math.round(cy3 - 13f), data.fngLabelText(), 19f, INK, true);
        }

        // gauge frame 712..969 x 483..504 (square corners), centred on cy3
        float gx1 = 712f;
        float gx2 = 969f;
        float gy1 = Math.round(cy3 - 12f);   // 483
        float gy2 = Math.round(cy3 + 9f);    // 504
        strokeRect(canvas, gx1, gy1, gx2, gy2, 2f, LINE);
        float midX = (gx1 + gx2) / 2f;
        vLine(canvas, midX + 0.5f, gy1 + 2f, gy2 - 2f, 1f, MID);
        if (data.hasFng) {
            float pctNow = Math.max(0f, Math.min(100f, data.fngNow));
            float fillX = gx1 + 2f + (gx2 - gx1 - 4f) * pctNow / 100f;
            rect.set(gx1 + 2f, gy1 + 2f, fillX, gy2 - 2f);
            fill.setColor(INK);
            canvas.drawRect(rect, fill);
        }
        drawLeft(canvas, gx1, gy2 + 4f, "0", 13f, MID, false);
        drawCenter(canvas, midX + 0.5f, gy2 + 4f, "50", 13f, MID, false);
        drawRight(canvas, gx2 - 1f, gy2 + 4f, "100", 13f, MID, false);

        hLine(canvas, R_L, DIV3_Y, R_R, DIV3_Y, 1f, HAIR);

        // ---- Row 4: 500-day rule (content y 592..726) ----
        int year = Calendar.getInstance().get(Calendar.YEAR);
        int month = Calendar.getInstance().get(Calendar.MONTH) + 1;
        int day = Calendar.getInstance().get(Calendar.DAY_OF_MONTH);
        int days = DashboardData.daysSinceBase(year, month, day);
        drawLeft(canvas, R_L, ROW4_TITLE_Y, data.baseHeadText(days), 16f, MID, false);
        rrect(canvas, R_L, ROW4_TOP, 989f, ROW4_BOT, 8f, 0, LINE, 2f);
        drawLeft(canvas, 524f, ROW4_TOP + 15f, "기준 대비 현재", 14f, MID, false);
        drawLeft(canvas, 524f, ROW4_TOP + 39f, data.baseNowText(), 18f, INK, true);
        drawRight(canvas, 970f, ROW4_TOP + 15f, data.basePctText(), 30f, INK, true);
        drawRight(canvas, 969f, ROW4_TOP + 54f, data.baseSubText(), 14f, MID, false);
        hLine(canvas, 524f, ROW4_TOP + 94.5f, 970f, ROW4_TOP + 94.5f, 1f, HAIR2);
        drawLeft(canvas, 524f, ROW4_TOP + 104f, DashboardData.FOOTER_NOTE, 15f, MID, false);
    }

    private void drawMetricCard(Canvas canvas, float x1, float x2, float y1, float y2,
                                float nameSize, float valueSize, float padLeft, float padRight,
                                String name, String value, String pct) {
        strokeRrect(canvas, x1, y1, x2, y2, 8f, LINE, 2f);
        drawLeft(canvas, x1 + padLeft, y1 + 13f, name, nameSize, MID, false);
        drawRight(canvas, x2 - padRight, y1 + 8f, pct, 21f, INK, true);
        drawLeft(canvas, x1 + padLeft, y1 + 43f, value, valueSize, INK, true);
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
            drawSun(canvas, cx, cy, 13f);
        }
    }

    /** Sun: ring (3px stroke) with 8 rays from r+7 to r+14 (v2.0 outline style). */
    private void drawSun(Canvas canvas, float cx, float cy, float r) {
        stroke.setColor(INK);
        stroke.setStrokeWidth(3f);
        canvas.drawCircle(cx, cy, r, stroke);
        for (int ang = 0; ang < 360; ang += 45) {
            double rad = Math.toRadians(ang);
            float cos = (float) Math.cos(rad);
            float sin = (float) Math.sin(rad);
            canvas.drawLine(cx + cos * (r + 7f), cy + sin * (r + 7f),
                    cx + cos * (r + 14f), cy + sin * (r + 14f), stroke);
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

    /** yTop is the ascender line: baseline = yTop + size. */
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
            // 새로고침 button 878..988 x 36..86
            if (vx >= BTN_X1 && vx <= BTN_X2 && vy >= BTN_Y1 && vy <= BTN_Y2) {
                if (listener != null) {
                    listener.onRefreshTap();
                }
                return true;
            }
            // date / subtitle area of the header -> settings dialog
            if (vx >= OUT_L && vx <= 760f && vy >= OUT_T && vy <= HEAD_LINE_Y) {
                if (listener != null) {
                    listener.onTitleTap();
                }
                return true;
            }
        }
        return true;
    }
}
