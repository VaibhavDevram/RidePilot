package com.ridepilot.app.service.touch;

/**
 * Bounded chronological entry recorded by {@link TouchInteractionManager}.
 */
public final class TouchLogEntry {

    private final long timestampMillis;
    private final TouchExecutionState state;
    private final TouchInteractionBackend backend;
    private final String actionSummary;
    private final String detail;
    private final boolean confirmedByApi;

    public TouchLogEntry(
            long timestampMillis,
            TouchExecutionState state,
            TouchInteractionBackend backend,
            String actionSummary,
            String detail,
            boolean confirmedByApi
    ) {
        this.timestampMillis = timestampMillis;
        this.state = state;
        this.backend = backend;
        this.actionSummary = actionSummary != null ? actionSummary : "";
        this.detail = detail != null ? detail : "";
        this.confirmedByApi = confirmedByApi;
    }

    public long getTimestampMillis() {
        return timestampMillis;
    }

    public TouchExecutionState getState() {
        return state;
    }

    public TouchInteractionBackend getBackend() {
        return backend;
    }

    public String getActionSummary() {
        return actionSummary;
    }

    public String getDetail() {
        return detail;
    }

    public boolean isConfirmedByApi() {
        return confirmedByApi;
    }
}
