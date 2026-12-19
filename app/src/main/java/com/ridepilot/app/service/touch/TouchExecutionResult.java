package com.ridepilot.app.service.touch;

/**
 * Immutable outcome of a touch execution attempt.
 * {@link #isConfirmedByApi()} is true strictly when the underlying Android API confirmed completion.
 */
public final class TouchExecutionResult {

    public static final String ERROR_NONE = "NONE";
    public static final String ERROR_INVALID_REQUEST = "INVALID_REQUEST";
    public static final String ERROR_DUPLICATE_IN_FLIGHT = "DUPLICATE_IN_FLIGHT";
    public static final String ERROR_SERVICE_DISCONNECTED = "SERVICE_DISCONNECTED";
    public static final String ERROR_SERVICE_INTERRUPTED = "SERVICE_INTERRUPTED";
    public static final String ERROR_DISPATCH_REJECTED = "DISPATCH_REJECTED";
    public static final String ERROR_GESTURE_CANCELLED = "GESTURE_CANCELLED";
    public static final String ERROR_TIMEOUT = "EXECUTION_TIMEOUT";
    public static final String ERROR_PRIVILEGE_UNAVAILABLE = "PRIVILEGE_UNAVAILABLE";
    public static final String ERROR_EXECUTION_EXCEPTION = "EXECUTION_EXCEPTION";

    private final GestureRequest request;
    private final TouchInteractionBackend backend;
    private final TouchExecutionState state;
    private final boolean confirmedByApi;
    private final long latencyMs;
    private final String errorCode;
    private final String message;
    private final long timestampMillis;

    public TouchExecutionResult(
            GestureRequest request,
            TouchInteractionBackend backend,
            TouchExecutionState state,
            boolean confirmedByApi,
            long latencyMs,
            String errorCode,
            String message,
            long timestampMillis
    ) {
        this.request = request;
        this.backend = backend;
        this.state = state;
        this.confirmedByApi = confirmedByApi;
        this.latencyMs = latencyMs;
        this.errorCode = errorCode != null ? errorCode : ERROR_NONE;
        this.message = message != null ? message : "";
        this.timestampMillis = timestampMillis;
    }

    public GestureRequest getRequest() {
        return request;
    }

    public TouchInteractionBackend getBackend() {
        return backend;
    }

    public TouchExecutionState getState() {
        return state;
    }

    public boolean isConfirmedByApi() {
        return confirmedByApi;
    }

    public long getLatencyMs() {
        return latencyMs;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getMessage() {
        return message;
    }

    public long getTimestampMillis() {
        return timestampMillis;
    }
}
