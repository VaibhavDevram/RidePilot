package com.ridepilot.app.service.adb;

/**
 * Truthful inspection of Android Wireless Debugging prerequisites on the host device.
 */
public final class AdbAvailabilityReport {

    private final int sdkVersion;
    private final boolean api30PlusSupported;
    private final boolean developerOptionsEnabled;
    private final boolean usbAdbEnabled;
    private final Boolean wirelessAdbEnabled;
    private final boolean wifiConnected;
    private final String summary;

    public AdbAvailabilityReport(
            int sdkVersion,
            boolean api30PlusSupported,
            boolean developerOptionsEnabled,
            boolean usbAdbEnabled,
            Boolean wirelessAdbEnabled,
            boolean wifiConnected,
            String summary
    ) {
        this.sdkVersion = sdkVersion;
        this.api30PlusSupported = api30PlusSupported;
        this.developerOptionsEnabled = developerOptionsEnabled;
        this.usbAdbEnabled = usbAdbEnabled;
        this.wirelessAdbEnabled = wirelessAdbEnabled;
        this.wifiConnected = wifiConnected;
        this.summary = summary != null ? summary : "";
    }

    public int getSdkVersion() {
        return sdkVersion;
    }

    public boolean isApi30PlusSupported() {
        return api30PlusSupported;
    }

    public boolean isDeveloperOptionsEnabled() {
        return developerOptionsEnabled;
    }

    public boolean isUsbAdbEnabled() {
        return usbAdbEnabled;
    }

    /**
     * Null when the OEM restricts reading adb_wifi_enabled from ordinary apps.
     */
    public Boolean getWirelessAdbEnabled() {
        return wirelessAdbEnabled;
    }

    public boolean isWifiConnected() {
        return wifiConnected;
    }

    public String getSummary() {
        return summary;
    }
}
