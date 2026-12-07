package dk.qlerup.flipclock;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class FlipFace extends View {
    private static final int FLIP_MS = 470;
    private static final Typeface NUMERAL = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    private static final Typeface DAY = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface DATE = Typeface.create("sans-serif-light", Typeface.NORMAL);
    private final Paint photo = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint shade = new Paint();
    private final Rect half = new Rect();
    private final Rect glyph = new Rect();
    private final Rect artwork = new Rect(0, 0, ClockTheme.ART_WIDTH, ClockTheme.ART_HEIGHT);
    private final Locale locale;
    private final DateTimeFormatter weekday;
    private final DateTimeFormatter date;
    private final Runnable ticker = this::tick;
    private ClockTheme theme;
    private ClockTheme.Plates plates;
    private Bitmap image;
    private final Paint sparkle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private LocalDate countdownDate;
    private String countdown = "";
    private String christmasCaption = "";
    private boolean use24Hour;
    private boolean showDate;
    private boolean showSeconds;
    private String oldTime = "";
    private String time = "";
    private String weekdayText = "";
    private String dateText = "";
    private long transition;

    FlipFace(Context context) {
        super(context);
        locale = getResources().getConfiguration().getLocales().get(0);
        weekday = DateTimeFormatter.ofPattern("EEEE", locale);
        date = DateTimeFormatter.ofPattern("d MMM", locale);
        text.setTextAlign(Paint.Align.CENTER);
    }

    void configure(ClockTheme theme, boolean use24Hour, boolean showDate, boolean showSeconds) {
        if (this.theme != theme || this.showSeconds != showSeconds) {
            String asset = "themes/" + theme.asset + (theme.isChristmas() ? ".jpg"
                    : showSeconds ? "-seconds.webp" : ".webp");
            try (InputStream stream = getContext().getAssets().open(asset)) {
                image = BitmapFactory.decodeStream(stream);
                if (theme.isChristmas()) {
                    image = stationFace(image, showSeconds ? theme.seconds : theme.minutes);
                }
            } catch (IOException error) {
                throw new IllegalStateException("Missing clock artwork", error);
            }
            this.theme = theme;
            this.plates = showSeconds ? theme.seconds : theme.minutes;
            this.showSeconds = showSeconds;
            time = "";
        }
        this.use24Hour = use24Hour;
        this.showDate = showDate;
        countdownDate = null;
        refresh(LocalDateTime.now());
        invalidate();
    }

    private void refresh(LocalDateTime now) {
        int hour = now.getHour();
        if (!use24Hour) hour = (hour + 11) % 12 + 1;
        int minute = now.getMinute();
        String next = showSeconds
                ? String.format(Locale.ROOT, "%02d%02d%02d", hour, minute, now.getSecond())
                : String.format(Locale.ROOT, "%02d%02d", hour, minute);
        String nextWeekday = now.format(weekday).toUpperCase(locale);
        String nextDate = now.format(date);
        boolean showCountdown = theme.christmasDay > 0;
        boolean countdownChanged = showCountdown && !now.toLocalDate().equals(countdownDate);
        if (countdownChanged) {
            countdownDate = now.toLocalDate();
            countdown = ChristmasCountdown.label(countdownDate, theme.christmasDay, locale);
            invalidate();
        }
        boolean timeChanged = !next.equals(time);
        if (timeChanged) {
            oldTime = time.isEmpty() ? next : time;
            time = next;
            transition = SystemClock.uptimeMillis();
            invalidate();
        }
        if (timeChanged || countdownChanged || !nextDate.equals(dateText) || getContentDescription() == null) {
            String spokenTime = time.substring(0, 2) + ":" + time.substring(2, 4);
            if (showSeconds) spokenTime += ":" + time.substring(4);
            setContentDescription(spokenTime + " " + nextDate + (showCountdown ? " " + countdown : ""));
        }
        if (theme.isChristmas() && (countdownDate == null || countdownChanged || !nextDate.equals(dateText))) {
            christmasCaption = showDate ? nextWeekday + "  " + nextDate : "";
            if (showCountdown) christmasCaption += (showDate ? "   \u2022   " : "") + countdown;
            countdownDate = now.toLocalDate();
        }
        if (!nextDate.equals(dateText)) {
            weekdayText = nextWeekday;
            dateText = nextDate;
            invalidate();
        }
    }

    private void tick() {
        refresh(LocalDateTime.now());
        postDelayed(ticker, 1000 - System.currentTimeMillis() % 1000);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        tick();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (image == null) return;
        canvas.drawColor(0xff131416);
        float width = Math.min(getWidth(), getHeight() * (1424f / 280f));
        float height = width * (280f / 1424f);
        canvas.save();
        canvas.translate((getWidth() - width) / 2, (getHeight() - height) / 2);
        canvas.scale(width / artwork.width(), height / artwork.height());
        canvas.drawBitmap(image, null, artwork, photo);
        if (theme.isChristmas()) {
            drawChristmas(canvas);
        } else if (showDate) {
            drawDate(canvas);
        }
        float progress = Math.min(1f, (SystemClock.uptimeMillis() - transition) / (float) FLIP_MS);
        boolean animating = false;
        for (int i = 0; i < plates.bounds.length; i++) {
            char oldDigit = oldTime.charAt(i);
            char digit = time.charAt(i);
            Rect plate = plates.bounds[i];
            if (progress < 1f && oldDigit != digit) {
                animating = true;
                drawFlip(canvas, plate, oldDigit, digit, progress);
            } else {
                drawHalf(canvas, plate, digit, true);
                drawHalf(canvas, plate, digit, false);
            }
        }
        canvas.restore();
        if (animating) postInvalidateOnAnimation();
    }

    private Bitmap stationFace(Bitmap landscape, ClockTheme.Plates layout) {
        Bitmap face = Bitmap.createBitmap(artwork.width(), artwork.height(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(face);
        canvas.drawBitmap(landscape, null, artwork, photo);
        Paint enamel = new Paint(Paint.ANTI_ALIAS_FLAG);
        Rect first = layout.bounds[0], last = layout.bounds[layout.bounds.length - 1];
        int left = first.left - 25, right = last.right + 25;
        int top = first.top - 20, bottom = first.bottom + 18;
        enamel.setColor(0xff724e33);
        canvas.drawRoundRect(left - 4, top - 4, right + 4, bottom + 7, 23, 23, enamel);
        enamel.setColor(0xffe6c688);
        canvas.drawRoundRect(left, top, right, bottom, 20, 20, enamel);
        enamel.setColor(0xff182c26);
        canvas.drawRoundRect(left + 5, top + 5, right - 5, bottom - 5, 16, 16, enamel);
        for (int i = 0; i < layout.bounds.length; i++) {
            Rect plate = layout.bounds[i];
            enamel.setColor(0xff305446);
            canvas.drawRoundRect(plate.left, plate.top, plate.right, plate.bottom, 10, 10, enamel);
            canvas.save();
            canvas.clipRect(plate.left, layout.hinge, plate.right, plate.bottom);
            enamel.setColor(0xff213e35);
            canvas.drawRoundRect(plate.left, plate.top, plate.right, plate.bottom, 10, 10, enamel);
            canvas.restore();
            enamel.setColor(0xff0d201b);
            canvas.drawRect(plate.left, layout.hinge - 2, plate.right, layout.hinge + 2, enamel);
            if (i > 0 && i % 2 == 0) {
                float x = (layout.bounds[i - 1].right + plate.left) / 2f;
                enamel.setColor(0xffe6c688);
                canvas.drawCircle(x, layout.hinge - 28, 6, enamel);
                canvas.drawCircle(x, layout.hinge + 28, 6, enamel);
            }
        }
        return face;
    }

    private void drawChristmas(Canvas canvas) {
        float elapsed = (SystemClock.uptimeMillis() % 60000) / 60000f;
        sparkle.setColor(0xcffff9df);
        for (int i = 0; i < 38; i++) {
            float x = (i * 359 % artwork.width()) + 8 * (float) Math.sin(elapsed * 6.283 + i);
            float y = ((i * 83 % artwork.height()) + elapsed * artwork.height() * (2 + i % 3)) % artwork.height();
            if (x > plates.bounds[0].left - 32 && x < plates.bounds[plates.bounds.length - 1].right + 32
                    && y > plates.bounds[0].top - 30 && y < plates.bounds[0].bottom + 30) continue;
            canvas.drawCircle(x, y, 1.8f + i % 3, sparkle);
        }
        if (!christmasCaption.isEmpty()) {
            text.clearShadowLayer();
            text.setTypeface(DAY);
            text.setTextScaleX(1);
            text.setTextSize(40);
            float halfWidth = Math.min(568f, text.measureText(christmasCaption) / 2f + 36);
            text.setTextScaleX(Math.min(1f, (2 * halfWidth - 64) / text.measureText(christmasCaption)));
            float center = artwork.exactCenterX();
            sparkle.setColor(0xffcfb176);
            canvas.drawRoundRect(center - halfWidth, 432, center + halfWidth, 501, 28, 28, sparkle);
            sparkle.setColor(0xff712e2a);
            canvas.drawRoundRect(center - halfWidth + 3, 435, center + halfWidth - 3, 498, 25, 25, sparkle);
            text.setColor(theme.dateColor);
            canvas.drawText(christmasCaption, center, 480, text);
        }
        postInvalidateDelayed(100);
    }

    private void drawDate(Canvas canvas) {
        text.clearShadowLayer();
        text.setColor(theme.dateColor);
        text.setTypeface(DAY);
        text.setTextScaleX(1f);
        text.setTextSize(31);
        canvas.drawText(weekdayText, 265, plates.hinge - 13, text);
        text.setTypeface(DATE);
        text.setTextSize(56);
        canvas.drawText(dateText, 265, plates.hinge + 61, text);
    }

    private void drawFlip(Canvas canvas, Rect plate, char previous, char next, float progress) {
        drawHalf(canvas, plate, next, true);
        drawHalf(canvas, plate, previous, false);
        boolean upper = progress < 0.5f;
        float flatten = Math.abs((float) Math.cos(Math.PI * progress));
        half.set(plate.left + 5, upper ? plate.top + 5 : plates.hinge + 2,
                plate.right - 5, upper ? plates.hinge - 2 : plate.bottom - 5);
        canvas.save();
        canvas.scale(1 + (1 - flatten) * 0.035f, Math.max(0.02f, flatten),
                plate.exactCenterX(), plates.hinge);
        canvas.clipRect(half);
        canvas.drawBitmap(image, half, half, photo);
        drawDigit(canvas, plate, upper ? previous : next);
        shade.setColor(((int) ((1f - flatten) * 94)) << 24);
        canvas.drawRect(half, shade);
        canvas.restore();
    }

    private void drawHalf(Canvas canvas, Rect plate, char value, boolean upper) {
        canvas.save();
        canvas.clipRect(plate.left, upper ? plate.top : plates.hinge + 3,
                plate.right, upper ? plates.hinge - 3 : plate.bottom);
        drawDigit(canvas, plate, value);
        canvas.restore();
    }

    private void drawDigit(Canvas canvas, Rect plate, char value) {
        text.setTypeface(NUMERAL);
        text.setColor(theme.glyphColor);
        text.setShadowLayer(1.6f, 0, 1.8f, theme == ClockTheme.IVORY ? 0x52fff6e3 : 0x88000000);
        text.setTextScaleX(1.07f);
        text.setTextSize(plate.height() * 0.86f);
        String digit = String.valueOf(value);
        text.getTextBounds(digit, 0, 1, glyph);
        float baseline = plates.hinge - glyph.exactCenterY();
        canvas.drawText(digit, plate.exactCenterX(), baseline, text);
    }
}
