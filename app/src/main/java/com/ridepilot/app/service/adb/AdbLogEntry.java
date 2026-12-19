package com.ridepilot.app.service.adb;

/**
 * Bounded chronological diagnostic entry emitted by {@link WirelessADBManager}.
 */
public final class AdbLogEntry {

    private final long timestampMillis;
    private final AdbConnectionState state;
    private final String title;
    private final String detail;

    public AdbLogEntry(long timestampMillis, AdbConnectionState state, String title, String detail) {
        this.timestampMillis = timestampMillis;
        this.state = state;
        this.title = title != null ? title : "";
        this.detail = detail != null ? detail : "";
    }

    public long getTimestampMillis() {
        return timestampMillis;
    }

    public AdbConnectionState getState() {
        return state;
    }

    public String getTitle() {
        return title;
    }

    public String getDetail() {
        return detail;
    }
}
