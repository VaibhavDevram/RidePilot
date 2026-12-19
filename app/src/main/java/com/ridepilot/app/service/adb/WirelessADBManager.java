package com.ridepilot.app.service.adb;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import java.net.InetAddress;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Standalone Wireless ADB communication manager built with documented Android SDK APIs
 * (Settings.Global, ConnectivityManager, NsdManager, KeyPairGenerator, TLSv1.3 sockets).
 *
 * <p>Never hardcodes pairing codes, ports, or tokens, and never assumes ordinary APKs hold
 * ADB shell UID 2000 privileges.
 */
public class WirelessADBManager {

    private static final String TAG = "WirelessADBMgr";
    public static final String SERVICE_TYPE_PAIRING = "_adb-tls-pairing._tcp.";
    public static final String SERVICE_TYPE_CONNECT = "_adb-tls-connect._tcp.";
    public static final int DEFAULT_TIMEOUT_MS = 10_000;
    private static final int MAX_LOG_ENTRIES = 100;
    private static final Pattern SIX_DIGIT_PAIRING_CODE = Pattern.compile("^\\d{6}$");

    public interface StateListener {
        void onAdbSnapshotUpdated(
                AdbConnectionState connectionState,
                AdbPairingState pairingState,
                AdbAuthState authState,
                String statusMessage,
                String remoteBanner,
                String keyFingerprint,
                List<AdbEndpointInfo> discoveredEndpoints,
                List<AdbLogEntry> logs
        );
    }

    private static volatile WirelessADBManager instance;

    public static WirelessADBManager getInstance() {
        WirelessADBManager local = instance;
        if (local == null) {
            synchronized (WirelessADBManager.class) {
                local = instance;
                if (local == null) {
                    local = new WirelessADBManager();
                    instance = local;
                }
            }
        }
        return local;
    }

    private final Object lock = new Object();
    private final AdbTransport transport;
    private final boolean testMode;
    private final Deque<AdbLogEntry> logs = new ArrayDeque<>(MAX_LOG_ENTRIES);
    private final List<AdbEndpointInfo> discoveredEndpoints = new ArrayList<>();
    private final CopyOnWriteArrayList<StateListener> listeners = new CopyOnWriteArrayList<>();

    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "RidePilot-WirelessAdbWorker");
        t.setDaemon(true);
        return t;
    });
    private final ScheduledExecutorService monitorScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "RidePilot-WirelessAdbMonitor");
        t.setDaemon(true);
        return t;
    });

    private volatile AdbConnectionState connectionState = AdbConnectionState.DISCONNECTED;
    private volatile AdbPairingState pairingState = AdbPairingState.NOT_PAIRED;
    private volatile AdbAuthState authState = AdbAuthState.UNAUTHENTICATED;
    private volatile String statusMessage = "Idle. Scan mDNS or enter Wireless Debugging endpoint.";
    private volatile String remoteBanner = "";
    private volatile String keyFingerprint = "";

    private NsdManager nsdManager;
    private NsdManager.DiscoveryListener pairingDiscoveryListener;
    private NsdManager.DiscoveryListener connectDiscoveryListener;
    private ScheduledFuture<?> healthMonitorTask;
    private AdbConnectionCallback activeCallback;

    private WirelessADBManager() {
        this.transport = new SocketAdbTransport();
        this.testMode = false;
    }

    /**
     * Test constructor allowing deterministic transport simulation on pure JVM without Android runtime.
     */
    public WirelessADBManager(AdbTransport transport) {
        this.transport = Objects.requireNonNull(transport, "transport");
        this.testMode = true;
    }

    public AdbConnectionState getConnectionState() {
        return connectionState;
    }

    public AdbPairingState getPairingState() {
        return pairingState;
    }

    public AdbAuthState getAuthState() {
        return authState;
    }

    public String getStatusMessage() {
        return statusMessage;
    }

    public String getRemoteBanner() {
        return remoteBanner;
    }

    public String getKeyFingerprint(Context context) {
        if (keyFingerprint.isEmpty()) {
            try {
                AdbKeyManager km = context != null
                        ? AdbKeyManager.loadOrCreate(context)
                        : AdbKeyManager.inMemoryForTest();
                keyFingerprint = km.getSha256Fingerprint();
            } catch (Throwable ignored) {
            }
        }
        return keyFingerprint;
    }

    public List<AdbEndpointInfo> getDiscoveredEndpoints() {
        synchronized (lock) {
            return Collections.unmodifiableList(new ArrayList<>(discoveredEndpoints));
        }
    }

    public List<AdbLogEntry> getLogs() {
        synchronized (lock) {
            return Collections.unmodifiableList(new ArrayList<>(logs));
        }
    }

    public void clearLogs() {
        synchronized (lock) {
            logs.clear();
        }
        notifyListeners(null);
    }

    public void addStateListener(StateListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
            notifySingleListener(listener, null);
        }
    }

    public void removeStateListener(StateListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    /**
     * Inspects documented Settings.Global & Wi-Fi state to determine Wireless Debugging readiness.
     */
    public AdbAvailabilityReport inspectAvailability(Context context) {
        int sdk = testMode ? 36 : Build.VERSION.SDK_INT;
        boolean apiSupported = sdk >= 30;
        if (context == null) {
            return new AdbAvailabilityReport(
                    sdk,
                    apiSupported,
                    false,
                    false,
                    null,
                    false,
                    "No Android Context provided."
            );
        }

        boolean devEnabled = Settings.Global.getInt(
                context.getContentResolver(),
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                0
        ) == 1;
        boolean usbAdb = Settings.Global.getInt(
                context.getContentResolver(),
                Settings.Global.ADB_ENABLED,
                0
        ) == 1;
        Boolean wirelessAdb = readWirelessAdbSettingSafely(context);
        boolean wifi = isWifiConnected(context);

        String summary;
        if (!apiSupported) {
            summary = "Wireless Debugging pairing requires Android 11 (API 30) or higher.";
        } else if (!devEnabled) {
            summary = "Developer Options disabled. Enable Developer Options & Wireless Debugging.";
        } else if (!wifi) {
            summary = "Wi-Fi disconnected. Android Wireless Debugging requires an active Wi-Fi connection.";
        } else if (Boolean.FALSE.equals(wirelessAdb)) {
            summary = "Wireless Debugging appears OFF in Settings. Toggle it ON under Developer Options.";
        } else {
            summary = "Ready for mDNS discovery / connection over Wi-Fi.";
        }

        return new AdbAvailabilityReport(sdk, apiSupported, devEnabled, usbAdb, wirelessAdb, wifi, summary);
    }

    public void openDeveloperOptions(Context context) {
        if (context == null) return;
        Intent devIntent = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(devIntent);
        } catch (Throwable ignored) {
            Intent fallback = new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                context.startActivity(fallback);
            } catch (Throwable ignored2) {
            }
        }
    }

    /**
     * Discovers _adb-tls-pairing._tcp and _adb-tls-connect._tcp services on the local network using NsdManager.
     */
    public void startDiscovery(Context context) {
        if (context == null) {
            updateState(AdbConnectionState.ERROR, pairingState, authState, "Context required for mDNS discovery.");
            return;
        }
        stopDiscovery();
        synchronized (lock) {
            discoveredEndpoints.clear();
        }
        NsdManager mgr = (NsdManager) context.getApplicationContext().getSystemService(Context.NSD_SERVICE);
        if (mgr == null) {
            updateState(AdbConnectionState.ERROR, pairingState, authState, "NsdManager unavailable on this device.");
            return;
        }
        nsdManager = mgr;
        updateState(AdbConnectionState.DISCOVERING, pairingState, authState, "Scanning Wi-Fi for Wireless Debugging services...");

        pairingDiscoveryListener = createDiscoveryListener(mgr, AdbEndpointInfo.Kind.PAIRING, SERVICE_TYPE_PAIRING);
        connectDiscoveryListener = createDiscoveryListener(mgr, AdbEndpointInfo.Kind.CONNECT, SERVICE_TYPE_CONNECT);

        try {
            mgr.discoverServices(SERVICE_TYPE_PAIRING, NsdManager.PROTOCOL_DNS_SD, pairingDiscoveryListener);
            mgr.discoverServices(SERVICE_TYPE_CONNECT, NsdManager.PROTOCOL_DNS_SD, connectDiscoveryListener);
        } catch (Throwable t) {
            updateState(AdbConnectionState.ERROR, pairingState, authState, "Discovery failed: " + t.getMessage());
        }
    }

    public void stopDiscovery() {
        NsdManager mgr = nsdManager;
        if (mgr != null) {
            if (pairingDiscoveryListener != null) {
                try {
                    mgr.stopServiceDiscovery(pairingDiscoveryListener);
                } catch (Throwable ignored) {
                }
                pairingDiscoveryListener = null;
            }
            if (connectDiscoveryListener != null) {
                try {
                    mgr.stopServiceDiscovery(connectDiscoveryListener);
                } catch (Throwable ignored) {
                }
                connectDiscoveryListener = null;
            }
        }
        if (connectionState == AdbConnectionState.DISCOVERING) {
            updateState(AdbConnectionState.DISCONNECTED, pairingState, authState, "Discovery stopped.");
        }
    }

    /**
     * Validates user-entered pairing parameters and executes the wireless pairing workflow.
     */
    public void pair(
            Context context,
            String host,
            int port,
            String pairingCode,
            int timeoutMs,
            AdbConnectionCallback callback
    ) {
        if (isInvalidHost(host) || isInvalidPort(port)) {
            reportImmediateError(callback, "INVALID_ENDPOINT", "Provide valid host IP and port (1..65535).");
            return;
        }
        String cleanCode = pairingCode != null ? pairingCode.trim() : "";
        if (!SIX_DIGIT_PAIRING_CODE.matcher(cleanCode).matches()) {
            reportImmediateError(callback, "INVALID_PAIRING_CODE", "Pairing code must be a user-entered 6-digit code.");
            return;
        }
        int effectiveTimeout = timeoutMs > 0 ? timeoutMs : DEFAULT_TIMEOUT_MS;
        String cleanHost = host.trim();

        synchronized (lock) {
            if (connectionState == AdbConnectionState.PAIRING || connectionState == AdbConnectionState.CONNECTING) {
                reportImmediateError(callback, "OPERATION_IN_PROGRESS", "Another ADB pairing/connection operation is active.");
                return;
            }
            pairingState = AdbPairingState.PAIRING_IN_PROGRESS;
            connectionState = AdbConnectionState.PAIRING;
            statusMessage = "Contacting pairing endpoint " + cleanHost + ":" + port + "...";
            appendLogLocked(connectionState, "Pairing started", statusMessage);
        }
        notifyListeners(context);
        if (callback != null) {
            callback.onStateChanged(connectionState, pairingState, authState, statusMessage);
        }

        worker.execute(() -> {
            try {
                AdbKeyManager km = loadKeyManager(context);
                AdbTransport.PairingProbeOutcome probe =
                        transport.probePairingEndpoint(cleanHost, port, effectiveTimeout, km);
                if (probe.reachable && probe.runtimeSpakeSupported) {
                    synchronized (lock) {
                        pairingState = AdbPairingState.PAIRED;
                        connectionState = AdbConnectionState.DISCONNECTED;
                        statusMessage = probe.message;
                        appendLogLocked(connectionState, "Pairing completed", statusMessage);
                    }
                    notifyListeners(context);
                    if (callback != null) {
                        callback.onStateChanged(connectionState, pairingState, authState, statusMessage);
                    }
                } else {
                    AdbPairingState nextPairState = probe.reachable
                            ? AdbPairingState.PAIRING_UNSUPPORTED_RUNTIME
                            : AdbPairingState.PAIRING_FAILED;
                    synchronized (lock) {
                        pairingState = nextPairState;
                        connectionState = AdbConnectionState.ERROR;
                        statusMessage = probe.message;
                        appendLogLocked(AdbConnectionState.ERROR, probe.errorCode, probe.message);
                    }
                    notifyListeners(context);
                    if (callback != null) {
                        callback.onStateChanged(connectionState, pairingState, authState, statusMessage);
                        callback.onError(probe.errorCode, probe.message);
                    }
                }
            } catch (Throwable t) {
                String msg = "Pairing error: " + t.getMessage();
                synchronized (lock) {
                    pairingState = AdbPairingState.PAIRING_FAILED;
                    connectionState = AdbConnectionState.ERROR;
                    statusMessage = msg;
                    appendLogLocked(AdbConnectionState.ERROR, "PAIRING_EXCEPTION", msg);
                }
                notifyListeners(context);
                if (callback != null) {
                    callback.onError("PAIRING_EXCEPTION", msg);
                }
            }
        });
    }

    /**
     * Connects and authenticates to a Wireless Debugging _adb-tls-connect._tcp endpoint.
     */
    public void connect(
            Context context,
            String host,
            int port,
            int timeoutMs,
            AdbConnectionCallback callback
    ) {
        if (isInvalidHost(host) || isInvalidPort(port)) {
            reportImmediateError(callback, "INVALID_ENDPOINT", "Provide valid host IP and port (1..65535).");
            return;
        }
        int effectiveTimeout = timeoutMs > 0 ? timeoutMs : DEFAULT_TIMEOUT_MS;
        String cleanHost = host.trim();

        synchronized (lock) {
            if (connectionState == AdbConnectionState.CONNECTING || connectionState == AdbConnectionState.PAIRING) {
                reportImmediateError(callback, "OPERATION_IN_PROGRESS", "Connection attempt already in progress.");
                return;
            }
            activeCallback = callback;
            stopMonitorLocked();
            connectionState = AdbConnectionState.CONNECTING;
            authState = AdbAuthState.AUTHENTICATING;
            remoteBanner = "";
            statusMessage = "Connecting & authenticating to " + cleanHost + ":" + port + "...";
            appendLogLocked(connectionState, "Connecting", statusMessage);
        }
        notifyListeners(context);
        if (callback != null) {
            callback.onStateChanged(connectionState, pairingState, authState, statusMessage);
        }

        worker.execute(() -> {
            try {
                AdbKeyManager km = loadKeyManager(context);
                keyFingerprint = km.getSha256Fingerprint();
                AdbTransport.ConnectOutcome outcome =
                        transport.connectAndAuthenticate(cleanHost, port, effectiveTimeout, km);
                if (outcome.success) {
                    synchronized (lock) {
                        connectionState = AdbConnectionState.CONNECTED;
                        authState = AdbAuthState.AUTHENTICATED;
                        if (pairingState == AdbPairingState.NOT_PAIRED) {
                            pairingState = AdbPairingState.PAIRED;
                        }
                        remoteBanner = outcome.remoteBanner != null ? outcome.remoteBanner : "";
                        statusMessage = "Connected: " + (remoteBanner.isEmpty() ? cleanHost + ":" + port : remoteBanner);
                        appendLogLocked(AdbConnectionState.CONNECTED, "Connected (Authenticated)", statusMessage);
                        startMonitorLocked(context);
                    }
                    notifyListeners(context);
                    if (callback != null) {
                        callback.onStateChanged(connectionState, pairingState, authState, statusMessage);
                        callback.onConnected(remoteBanner);
                    }
                } else {
                    AdbConnectionState errState = outcome.authRejected
                            ? AdbConnectionState.AUTH_FAILED
                            : AdbConnectionState.ERROR;
                    AdbAuthState nextAuth = outcome.authRejected
                            ? AdbAuthState.AUTH_REJECTED
                            : AdbAuthState.UNAUTHENTICATED;
                    synchronized (lock) {
                        connectionState = errState;
                        authState = nextAuth;
                        statusMessage = outcome.message;
                        appendLogLocked(errState, outcome.errorCode, outcome.message);
                    }
                    notifyListeners(context);
                    if (callback != null) {
                        callback.onStateChanged(connectionState, pairingState, authState, statusMessage);
                        callback.onError(outcome.errorCode, outcome.message);
                    }
                }
            } catch (Throwable t) {
                String msg = "ADB connect failed: " + t.getMessage();
                synchronized (lock) {
                    connectionState = AdbConnectionState.ERROR;
                    authState = AdbAuthState.UNAUTHENTICATED;
                    statusMessage = msg;
                    appendLogLocked(AdbConnectionState.ERROR, "CONNECT_EXCEPTION", msg);
                }
                notifyListeners(context);
                if (callback != null) {
                    callback.onError("CONNECT_EXCEPTION", msg);
                }
            }
        });
    }

    /**
     * Cleanly closes any active ADB socket and notifies listeners.
     */
    public void disconnect(String reason) {
        String cleanReason = (reason != null && !reason.trim().isEmpty())
                ? reason.trim()
                : "Disconnected by user.";
        AdbConnectionCallback cb;
        synchronized (lock) {
            stopMonitorLocked();
            transport.disconnect();
            cb = activeCallback;
            activeCallback = null;
            connectionState = AdbConnectionState.DISCONNECTED;
            authState = AdbAuthState.UNAUTHENTICATED;
            remoteBanner = "";
            statusMessage = cleanReason;
            appendLogLocked(AdbConnectionState.DISCONNECTED, "Disconnected", cleanReason);
        }
        notifyListeners(null);
        if (cb != null) {
            cb.onStateChanged(connectionState, pairingState, authState, cleanReason);
            cb.onDisconnected(cleanReason);
        }
    }

    /**
     * Checks whether an active ADB connection dropped unexpectedly (e.g. Wi-Fi off / Wireless Debugging disabled).
     */
    public void verifyActiveConnectionHealth() {
        AdbConnectionCallback cb = null;
        boolean interrupted = false;
        synchronized (lock) {
            if (connectionState == AdbConnectionState.CONNECTED && !transport.isConnectionAlive()) {
                interrupted = true;
                stopMonitorLocked();
                transport.disconnect();
                cb = activeCallback;
                activeCallback = null;
                connectionState = AdbConnectionState.DISCONNECTED;
                authState = AdbAuthState.UNAUTHENTICATED;
                remoteBanner = "";
                statusMessage = "ADB connection interrupted (socket closed or Wireless Debugging disabled).";
                appendLogLocked(AdbConnectionState.ERROR, "CONNECTION_INTERRUPTED", statusMessage);
            }
        }
        if (interrupted) {
            notifyListeners(null);
            if (cb != null) {
                cb.onStateChanged(connectionState, pairingState, authState, statusMessage);
                cb.onError("CONNECTION_INTERRUPTED", statusMessage);
                cb.onDisconnected(statusMessage);
            }
        }
    }

    private void startMonitorLocked(Context context) {
        stopMonitorLocked();
        healthMonitorTask = monitorScheduler.scheduleWithFixedDelay(
                () -> {
                    if (context != null && connectionState == AdbConnectionState.CONNECTED && !isWifiConnected(context)) {
                        transport.disconnect();
                    }
                    verifyActiveConnectionHealth();
                },
                4,
                4,
                TimeUnit.SECONDS
        );
    }

    private void stopMonitorLocked() {
        if (healthMonitorTask != null) {
            healthMonitorTask.cancel(false);
            healthMonitorTask = null;
        }
    }

    private NsdManager.DiscoveryListener createDiscoveryListener(
            NsdManager mgr,
            AdbEndpointInfo.Kind kind,
            String serviceType
    ) {
        return new NsdManager.DiscoveryListener() {
            @Override
            public void onDiscoveryStarted(String regType) {
                appendLogSafe(AdbConnectionState.DISCOVERING, "Discovery started", serviceType);
            }

            @Override
            public void onServiceFound(NsdServiceInfo serviceInfo) {
                try {
                    mgr.resolveService(serviceInfo, new NsdManager.ResolveListener() {
                        @Override
                        public void onResolveFailed(NsdServiceInfo info, int errorCode) {
                            appendLogSafe(AdbConnectionState.ERROR, "mDNS resolve failed", serviceType + " code=" + errorCode);
                        }

                        @Override
                        public void onServiceResolved(NsdServiceInfo info) {
                            InetAddress host = info.getHost();
                            int port = info.getPort();
                            if (host == null || port <= 0) return;
                            String hostAddr = host.getHostAddress();
                            if (hostAddr == null || hostAddr.isEmpty()) return;

                            AdbEndpointInfo endpoint = new AdbEndpointInfo(
                                    kind,
                                    info.getServiceName(),
                                    hostAddr,
                                    port,
                                    System.currentTimeMillis()
                            );
                            synchronized (lock) {
                                discoveredEndpoints.removeIf(e ->
                                        e.getKind() == kind && e.getHost().equals(hostAddr) && e.getPort() == port);
                                discoveredEndpoints.add(endpoint);
                                if (kind == AdbEndpointInfo.Kind.PAIRING && pairingState == AdbPairingState.NOT_PAIRED) {
                                    pairingState = AdbPairingState.PAIRING_DISCOVERED;
                                }
                                statusMessage = "Found " + kind.name() + " at " + hostAddr + ":" + port;
                                appendLogLocked(AdbConnectionState.DISCOVERING, "Resolved " + kind.name(), hostAddr + ":" + port);
                            }
                            notifyListeners(null);
                        }
                    });
                } catch (Throwable ignored) {
                }
            }

            @Override
            public void onServiceLost(NsdServiceInfo serviceInfo) {
                String lostName = serviceInfo.getServiceName();
                synchronized (lock) {
                    discoveredEndpoints.removeIf(e -> e.getServiceName().equals(lostName));
                }
                notifyListeners(null);
            }

            @Override
            public void onDiscoveryStopped(String type) {
            }

            @Override
            public void onStartDiscoveryFailed(String type, int errorCode) {
                appendLogSafe(AdbConnectionState.ERROR, "Discovery start failed", type + " code=" + errorCode);
            }

            @Override
            public void onStopDiscoveryFailed(String type, int errorCode) {
            }
        };
    }

    private AdbKeyManager loadKeyManager(Context context) throws Exception {
        return context != null ? AdbKeyManager.loadOrCreate(context) : AdbKeyManager.inMemoryForTest();
    }

    private void reportImmediateError(AdbConnectionCallback callback, String code, String msg) {
        synchronized (lock) {
            statusMessage = msg;
            appendLogLocked(AdbConnectionState.ERROR, code, msg);
        }
        notifyListeners(null);
        if (callback != null) {
            callback.onError(code, msg);
        }
    }

    private void updateState(
            AdbConnectionState conn,
            AdbPairingState pair,
            AdbAuthState auth,
            String msg
    ) {
        synchronized (lock) {
            connectionState = conn;
            pairingState = pair;
            authState = auth;
            statusMessage = msg;
            appendLogLocked(conn, conn.name(), msg);
        }
        notifyListeners(null);
    }

    private void appendLogSafe(AdbConnectionState state, String title, String detail) {
        synchronized (lock) {
            appendLogLocked(state, title, detail);
        }
        notifyListeners(null);
    }

    private void appendLogLocked(AdbConnectionState state, String title, String detail) {
        if (logs.size() >= MAX_LOG_ENTRIES) {
            logs.removeFirst();
        }
        logs.addLast(new AdbLogEntry(System.currentTimeMillis(), state, title, detail));
        if (!testMode) {
            try {
                Log.i(TAG, state.name() + " | " + title + ": " + detail);
            } catch (Throwable ignored) {
            }
        }
    }

    private void notifyListeners(Context context) {
        for (StateListener l : listeners) {
            notifySingleListener(l, context);
        }
    }

    private void notifySingleListener(StateListener listener, Context context) {
        AdbConnectionState cs;
        AdbPairingState ps;
        AdbAuthState as;
        String msg;
        String banner;
        String fp = getKeyFingerprint(context);
        List<AdbEndpointInfo> endpointsSnapshot;
        List<AdbLogEntry> logSnapshot;
        synchronized (lock) {
            cs = connectionState;
            ps = pairingState;
            as = authState;
            msg = statusMessage;
            banner = remoteBanner;
            endpointsSnapshot = Collections.unmodifiableList(new ArrayList<>(discoveredEndpoints));
            logSnapshot = Collections.unmodifiableList(new ArrayList<>(logs));
        }
        try {
            listener.onAdbSnapshotUpdated(cs, ps, as, msg, banner, fp, endpointsSnapshot, logSnapshot);
        } catch (Throwable ignored) {
        }
    }

    private static Boolean readWirelessAdbSettingSafely(Context context) {
        try {
            int val = Settings.Global.getInt(context.getContentResolver(), "adb_wifi_enabled", -1);
            if (val == 1) return Boolean.TRUE;
            if (val == 0) return Boolean.FALSE;
            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isWifiConnected(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network active = cm.getActiveNetwork();
            if (active == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isInvalidHost(String host) {
        return host == null || host.trim().isEmpty();
    }

    private static boolean isInvalidPort(int port) {
        return port < 1 || port > 65535;
    }
}
