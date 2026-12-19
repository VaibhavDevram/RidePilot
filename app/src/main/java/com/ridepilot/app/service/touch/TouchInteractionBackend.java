package com.ridepilot.app.service.touch;

/**
 * Supported touch-interaction backends evaluated or executed by {@link TouchInteractionManager}.
 */
public enum TouchInteractionBackend {
    /**
     * Public AccessibilityService.dispatchGesture(GestureDescription, ...) API (API 24+).
     * Supported in ordinary third-party APKs when enabled by the user.
     */
    ACCESSIBILITY_DISPATCH_GESTURE("Accessibility dispatchGesture()"),

    /**
     * android.app.UiAutomation input injection (API 18+).
     * Only available inside an active Instrumentation process (am instrument / androidTest).
     */
    UI_AUTOMATION("UiAutomation (Instrumentation)"),

    /**
     * android.hardware.input.InputManager hidden injectInputEvent path.
     * Requires signature|privileged INJECT_EVENTS or ADB shell UID 2000; unavailable in normal APKs.
     */
    INPUT_MANAGER("InputManager (INJECT_EVENTS)");

    private final String displayName;

    TouchInteractionBackend(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
