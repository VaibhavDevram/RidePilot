package com.ridepilot.app.service.adb;

/**
 * Transport abstraction for ADB protocol handshake, keepalive check, and disconnection.
 */
public interface AdbTransport {

    final class ConnectOutcome {
        public final boolean success;
        public final boolean authRejected;
        public final String errorCode;
        public final String message;
        public final String remoteBanner;

        private ConnectOutcome(
                boolean success,
                boolean authRejected,
                String errorCode,
                String message,
                String remoteBanner
        ) {
            this.success = success;
            this.authRejected = authRejected;
            this.errorCode = errorCode;
            this.message = message;
            this.remoteBanner = remoteBanner;
        }

        public static ConnectOutcome ok(String banner) {
            return new ConnectOutcome(true, false, "NONE", "Authenticated ADB connection established.", banner);
        }

        public static ConnectOutcome authError(String code, String message) {
            return new ConnectOutcome(false, true, code, message, "");
        }

        public static ConnectOutcome failure(String code, String message) {
            return new ConnectOutcome(false, false, code, message, "");
        }
    }

    final class PairingProbeOutcome {
        public final boolean reachable;
        public final boolean runtimeSpakeSupported;
        public final String errorCode;
        public final String message;

        public PairingProbeOutcome(
                boolean reachable,
                boolean runtimeSpakeSupported,
                String errorCode,
                String message
        ) {
            this.reachable = reachable;
            this.runtimeSpakeSupported = runtimeSpakeSupported;
            this.errorCode = errorCode;
            this.message = message;
        }
    }

    ConnectOutcome connectAndAuthenticate(String host, int port, int timeoutMs, AdbKeyManager keyManager);

    PairingProbeOutcome probePairingEndpoint(String host, int port, int timeoutMs, AdbKeyManager keyManager);

    boolean isConnectionAlive();

    void disconnect();
}
