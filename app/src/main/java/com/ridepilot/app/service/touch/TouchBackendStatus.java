package com.ridepilot.app.service.touch;

/**
 * Truthful runtime capability report for a touch-interaction backend.
 */
public final class TouchBackendStatus {

    private final TouchInteractionBackend backend;
    private final boolean available;
    private final boolean worksInOrdinaryApk;
    private final String statusSummary;
    private final String permissionRequirement;
    private final String androidVersionNotes;

    public TouchBackendStatus(
            TouchInteractionBackend backend,
            boolean available,
            boolean worksInOrdinaryApk,
            String statusSummary,
            String permissionRequirement,
            String androidVersionNotes
    ) {
        this.backend = backend;
        this.available = available;
        this.worksInOrdinaryApk = worksInOrdinaryApk;
        this.statusSummary = statusSummary;
        this.permissionRequirement = permissionRequirement;
        this.androidVersionNotes = androidVersionNotes;
    }

    public TouchInteractionBackend getBackend() {
        return backend;
    }

    public boolean isAvailable() {
        return available;
    }

    public boolean worksInOrdinaryApk() {
        return worksInOrdinaryApk;
    }

    public String getStatusSummary() {
        return statusSummary;
    }

    public String getPermissionRequirement() {
        return permissionRequirement;
    }

    public String getAndroidVersionNotes() {
        return androidVersionNotes;
    }
}
