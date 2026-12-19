package com.ridepilot.app.service.adb;

/**
 * Overall lifecycle state of {@link WirelessADBManager}.
 */
public enum AdbConnectionState {
    UNAVAILABLE,
    DISCONNECTED,
    DISCOVERING,
    PAIRING,
    CONNECTING,
    CONNECTED,
    AUTH_FAILED,
    ERROR
}
