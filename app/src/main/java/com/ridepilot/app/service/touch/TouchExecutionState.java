package com.ridepilot.app.service.touch;

/**
 * Explicit lifecycle state of {@link TouchInteractionManager}.
 */
public enum TouchExecutionState {
    IDLE,
    DISPATCHING,
    COMPLETED,
    CANCELLED,
    FAILED,
    DISCONNECTED
}
