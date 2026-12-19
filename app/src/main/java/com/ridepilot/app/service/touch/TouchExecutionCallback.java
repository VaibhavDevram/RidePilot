package com.ridepilot.app.service.touch;

/**
 * Callback interface for callers awaiting real touch execution outcomes.
 */
public interface TouchExecutionCallback {
    default void onStateChanged(TouchExecutionState newState) {}

    void onCompleted(TouchExecutionResult result);

    void onError(TouchExecutionResult errorResult);
}
