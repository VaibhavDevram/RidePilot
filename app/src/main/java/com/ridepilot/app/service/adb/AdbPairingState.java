package com.ridepilot.app.service.adb;

/**
 * Pairing workflow state for Android Wireless Debugging.
 */
public enum AdbPairingState {
    NOT_PAIRED,
    PAIRING_DISCOVERED,
    PAIRING_IN_PROGRESS,
    PAIRED,
    PAIRING_FAILED,
    PAIRING_UNSUPPORTED_RUNTIME
}
