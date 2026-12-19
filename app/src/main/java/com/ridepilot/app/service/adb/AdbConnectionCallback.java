package com.ridepilot.app.service.adb;

/**
 * Callback interface for {@link WirelessADBManager} connection and pairing events.
 */
public interface AdbConnectionCallback {
    default void onStateChanged(
            AdbConnectionState connectionState,
            AdbPairingState pairingState,
            AdbAuthState authState,
            String detail
    ) {}

    default void onConnected(String remoteDeviceBanner) {}

    default void onDisconnected(String reason) {}

    default void onError(String errorCode, String reason) {}
}
