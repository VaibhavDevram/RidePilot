package com.ridepilot.app.service.touch;

/**
 * Gesture primitives supported by {@link TouchInteractionManager}.
 */
public enum GestureType {
    TAP("Tap"),
    LONG_PRESS("Long Press"),
    SWIPE("Swipe");

    private final String displayName;

    GestureType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
