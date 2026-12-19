package com.ridepilot.app.service.touch;

import java.util.Locale;

/**
 * Immutable touch-gesture specification with coordinate and duration validation.
 */
public final class GestureRequest {

    public static final long MIN_GESTURE_DURATION_MS = 10L;
    public static final long DEFAULT_TAP_DURATION_MS = 45L;
    public static final long DEFAULT_LONG_PRESS_DURATION_MS = 650L;
    public static final long DEFAULT_SWIPE_DURATION_MS = 280L;
    public static final long MAX_GESTURE_DURATION_MS = 15_000L;
    public static final float MAX_REASONABLE_COORDINATE_PX = 10_000f;

    private final GestureType type;
    private final float startX;
    private final float startY;
    private final float endX;
    private final float endY;
    private final long durationMs;
    private final boolean microMove;
    private final String targetLabel;

    public GestureRequest(
            GestureType type,
            float startX,
            float startY,
            float endX,
            float endY,
            long durationMs,
            boolean microMove,
            String targetLabel
    ) {
        this.type = type;
        this.startX = startX;
        this.startY = startY;
        this.endX = endX;
        this.endY = endY;
        this.durationMs = durationMs;
        this.microMove = microMove;
        this.targetLabel = targetLabel != null ? targetLabel : "";
    }

    public static GestureRequest tap(float x, float y, long durationMs, boolean microMove, String label) {
        return new GestureRequest(GestureType.TAP, x, y, x, y, durationMs, microMove, label);
    }

    public static GestureRequest longPress(float x, float y, long durationMs, String label) {
        return new GestureRequest(GestureType.LONG_PRESS, x, y, x, y, durationMs, false, label);
    }

    public static GestureRequest swipe(
            float startX,
            float startY,
            float endX,
            float endY,
            long durationMs,
            String label
    ) {
        return new GestureRequest(GestureType.SWIPE, startX, startY, endX, endY, durationMs, false, label);
    }

    public GestureType getType() {
        return type;
    }

    public float getStartX() {
        return startX;
    }

    public float getStartY() {
        return startY;
    }

    public float getEndX() {
        return endX;
    }

    public float getEndY() {
        return endY;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public boolean isMicroMove() {
        return microMove;
    }

    public String getTargetLabel() {
        return targetLabel;
    }

    /**
     * Validates parameters prior to touching system APIs. Returns null when valid.
     */
    public String validate() {
        if (type == null) {
            return "Gesture type must not be null.";
        }
        if (!isFiniteInRange(startX) || !isFiniteInRange(startY)) {
            return "Start coordinates must be finite values within 0.." + (int) MAX_REASONABLE_COORDINATE_PX + " px.";
        }
        if (startX <= 0f || startY <= 0f) {
            return "Start coordinates must be > 0 px.";
        }
        if (durationMs < MIN_GESTURE_DURATION_MS || durationMs > MAX_GESTURE_DURATION_MS) {
            return "Duration must be between " + MIN_GESTURE_DURATION_MS + " ms and " + MAX_GESTURE_DURATION_MS + " ms.";
        }
        if (type == GestureType.SWIPE) {
            if (!isFiniteInRange(endX) || !isFiniteInRange(endY) || endX <= 0f || endY <= 0f) {
                return "Swipe end coordinates must be finite values > 0 px.";
            }
            float dx = endX - startX;
            float dy = endY - startY;
            double distance = Math.hypot(dx, dy);
            if (distance < 20.0) {
                return "Swipe distance must be at least 20 px.";
            }
        }
        return null;
    }

    public String toShortSummary() {
        String prefix = targetLabel.isEmpty() ? "" : "[" + targetLabel + "] ";
        if (type == GestureType.SWIPE) {
            return String.format(
                    Locale.US,
                    "%sSwipe (%.0f,%.0f)->(%.0f,%.0f) %dms",
                    prefix, startX, startY, endX, endY, durationMs
            );
        }
        return String.format(
                Locale.US,
                "%s%s (%.0f,%.0f) %dms",
                prefix, type.getDisplayName(), startX, startY, durationMs
        );
    }

    private static boolean isFiniteInRange(float v) {
        return !Float.isNaN(v) && !Float.isInfinite(v) && v >= 0f && v <= MAX_REASONABLE_COORDINATE_PX;
    }
}
