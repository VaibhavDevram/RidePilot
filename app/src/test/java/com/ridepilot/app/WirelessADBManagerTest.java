package com.ridepilot.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.ridepilot.app.service.adb.AdbAuthState;
import com.ridepilot.app.service.adb.AdbConnectionCallback;
import com.ridepilot.app.service.adb.AdbConnectionState;
import com.ridepilot.app.service.adb.AdbKeyManager;
import com.ridepilot.app.service.adb.AdbPairingState;
import com.ridepilot.app.service.adb.AdbTransport;
import com.ridepilot.app.service.adb.WirelessADBManager;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class WirelessADBManagerTest {

    private static final class FakeAdbTransport implements AdbTransport {
        volatile boolean alive = false;
        AdbTransport.ConnectOutcome nextConnect = ConnectOutcome.ok("device::model=RMX5101");
        AdbTransport.PairingProbeOutcome nextProbe = new PairingProbeOutcome(
                true,
                false,
                "SPAKE2_EXPORTER_UNAVAILABLE",
                "SPAKE2 exporter not exposed in framework SSLSocket."
        );
        int disconnectCount = 0;

        @Override
        public ConnectOutcome connectAndAuthenticate(String host, int port, int timeoutMs, AdbKeyManager keyManager) {
            alive = nextConnect.success;
            return nextConnect;
        }

        @Override
        public PairingProbeOutcome probePairingEndpoint(String host, int port, int timeoutMs, AdbKeyManager keyManager) {
            return nextProbe;
        }

        @Override
        public boolean isConnectionAlive() {
            return alive;
        }

        @Override
        public void disconnect() {
            alive = false;
            disconnectCount++;
        }
    }

    @Test
    public void connectsAuthenticatesAndDisconnectsCleanly() throws Exception {
        FakeAdbTransport transport = new FakeAdbTransport();
        WirelessADBManager mgr = new WirelessADBManager(transport);

        CountDownLatch connectedLatch = new CountDownLatch(1);
        CountDownLatch disconnectedLatch = new CountDownLatch(1);
        AtomicReference<String> bannerRef = new AtomicReference<>();

        mgr.connect(null, "192.168.1.40", 37123, 5000, new AdbConnectionCallback() {
            @Override
            public void onConnected(String remoteDeviceBanner) {
                bannerRef.set(remoteDeviceBanner);
                connectedLatch.countDown();
            }

            @Override
            public void onDisconnected(String reason) {
                disconnectedLatch.countDown();
            }
        });

        assertTrue(connectedLatch.await(3, TimeUnit.SECONDS));
        assertEquals("device::model=RMX5101", bannerRef.get());
        assertEquals(AdbConnectionState.CONNECTED, mgr.getConnectionState());
        assertEquals(AdbAuthState.AUTHENTICATED, mgr.getAuthState());

        mgr.disconnect("Manual disconnect");
        assertTrue(disconnectedLatch.await(2, TimeUnit.SECONDS));
        assertEquals(AdbConnectionState.DISCONNECTED, mgr.getConnectionState());
        assertEquals(AdbAuthState.UNAUTHENTICATED, mgr.getAuthState());
        assertTrue(transport.disconnectCount >= 1);
    }

    @Test
    public void reportsAuthFailureSeparatelyFromNetworkError() throws Exception {
        FakeAdbTransport transport = new FakeAdbTransport();
        transport.nextConnect = AdbTransport.ConnectOutcome.authError(
                "TLS_AUTH_REJECTED",
                "ADB rejected certificate"
        );
        WirelessADBManager mgr = new WirelessADBManager(transport);

        CountDownLatch errLatch = new CountDownLatch(1);
        AtomicReference<String> codeRef = new AtomicReference<>();
        mgr.connect(null, "192.168.1.40", 40111, 5000, new AdbConnectionCallback() {
            @Override
            public void onError(String errorCode, String reason) {
                codeRef.set(errorCode);
                errLatch.countDown();
            }
        });

        assertTrue(errLatch.await(3, TimeUnit.SECONDS));
        assertEquals("TLS_AUTH_REJECTED", codeRef.get());
        assertEquals(AdbConnectionState.AUTH_FAILED, mgr.getConnectionState());
        assertEquals(AdbAuthState.AUTH_REJECTED, mgr.getAuthState());
    }

    @Test
    public void detectsUnexpectedConnectionInterruption() throws Exception {
        FakeAdbTransport transport = new FakeAdbTransport();
        WirelessADBManager mgr = new WirelessADBManager(transport);

        CountDownLatch connected = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        mgr.connect(null, "192.168.1.40", 39999, 5000, new AdbConnectionCallback() {
            @Override
            public void onConnected(String remoteDeviceBanner) {
                connected.countDown();
            }

            @Override
            public void onError(String errorCode, String reason) {
                if ("CONNECTION_INTERRUPTED".equals(errorCode)) {
                    interrupted.countDown();
                }
            }
        });
        assertTrue(connected.await(3, TimeUnit.SECONDS));

        transport.alive = false;
        mgr.verifyActiveConnectionHealth();
        assertTrue(interrupted.await(2, TimeUnit.SECONDS));
        assertEquals(AdbConnectionState.DISCONNECTED, mgr.getConnectionState());
    }

    @Test
    public void rejectsInvalidInputsAndDoesNotFakePairing() throws Exception {
        FakeAdbTransport transport = new FakeAdbTransport();
        WirelessADBManager mgr = new WirelessADBManager(transport);

        CountDownLatch badHostLatch = new CountDownLatch(1);
        mgr.connect(null, "", 0, 5000, new AdbConnectionCallback() {
            @Override
            public void onError(String errorCode, String reason) {
                if ("INVALID_ENDPOINT".equals(errorCode)) {
                    badHostLatch.countDown();
                }
            }
        });
        assertTrue(badHostLatch.await(2, TimeUnit.SECONDS));

        CountDownLatch badCodeLatch = new CountDownLatch(1);
        mgr.pair(null, "192.168.1.40", 37000, "12", 5000, new AdbConnectionCallback() {
            @Override
            public void onError(String errorCode, String reason) {
                if ("INVALID_PAIRING_CODE".equals(errorCode)) {
                    badCodeLatch.countDown();
                }
            }
        });
        assertTrue(badCodeLatch.await(2, TimeUnit.SECONDS));

        CountDownLatch honestPairingLatch = new CountDownLatch(1);
        mgr.pair(null, "192.168.1.40", 37000, "123456", 5000, new AdbConnectionCallback() {
            @Override
            public void onError(String errorCode, String reason) {
                if ("SPAKE2_EXPORTER_UNAVAILABLE".equals(errorCode)) {
                    honestPairingLatch.countDown();
                }
            }
        });
        assertTrue(honestPairingLatch.await(3, TimeUnit.SECONDS));
        assertEquals(AdbPairingState.PAIRING_UNSUPPORTED_RUNTIME, mgr.getPairingState());
        assertFalse(mgr.getLogs().isEmpty());
    }

    @Test
    public void keyManagerGeneratesUniqueKeysWithFingerprint() throws Exception {
        AdbKeyManager k1 = AdbKeyManager.inMemoryForTest();
        AdbKeyManager k2 = AdbKeyManager.inMemoryForTest();
        assertFalse(k1.getSha256Fingerprint().isEmpty());
        assertFalse(k1.getSha256Fingerprint().equals(k2.getSha256Fingerprint()));
        assertTrue(k1.getAdbPublicKeyLine().endsWith(" ridepilot@wireless-adb"));
    }
}
