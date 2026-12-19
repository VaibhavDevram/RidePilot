package com.ridepilot.app.service.adb;

/**
 * Discovered mDNS Wireless Debugging service endpoint.
 */
public final class AdbEndpointInfo {

    public enum Kind {
        PAIRING,
        CONNECT
    }

    private final Kind kind;
    private final String serviceName;
    private final String host;
    private final int port;
    private final long discoveredAtMillis;

    public AdbEndpointInfo(Kind kind, String serviceName, String host, int port, long discoveredAtMillis) {
        this.kind = kind;
        this.serviceName = serviceName != null ? serviceName : "";
        this.host = host != null ? host : "";
        this.port = port;
        this.discoveredAtMillis = discoveredAtMillis;
    }

    public Kind getKind() {
        return kind;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public long getDiscoveredAtMillis() {
        return discoveredAtMillis;
    }
}
