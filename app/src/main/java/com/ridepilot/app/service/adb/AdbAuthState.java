package com.ridepilot.app.service.adb;

/**
 * Cryptographic / TLS peer authentication state during ADB connection.
 */
public enum AdbAuthState {
    UNAUTHENTICATED,
    AUTHENTICATING,
    AUTHENTICATED,
    AUTH_REJECTED
}
