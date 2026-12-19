package com.ridepilot.app.service.adb;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;

import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509TrustManager;

/**
 * Documented ADB wire-protocol transport implementing CNXN / STLS (TLSv1.3) and AUTH packets
 * without relying on hidden Android system APIs or hardcoded credentials.
 */
public final class SocketAdbTransport implements AdbTransport {

    private static final int CMD_CNXN = 0x4E584E43; // "CNXN"
    private static final int CMD_AUTH = 0x48545541; // "AUTH"
    private static final int CMD_STLS = 0x534C5453; // "STLS"
    private static final int ADB_VERSION = 0x01000001;
    private static final int ADB_MAXDATA = 1024 * 1024;
    private static final int STLS_VERSION_MIN = 0x01000000;

    private static final int AUTH_TYPE_TOKEN = 1;
    private static final int AUTH_TYPE_SIGNATURE = 2;
    private static final int AUTH_TYPE_RSAPUBLICKEY = 3;

    private static final byte[] CNXN_BANNER =
            ("host::features=shell_v2,cmd,stat_v2,ls_v2,abb,sendrecv_v2\0")
                    .getBytes(StandardCharsets.UTF_8);

    private volatile Socket activeSocket;
    private volatile InputStream activeIn;
    private volatile OutputStream activeOut;

    private static final class AdbPacket {
        final int command;
        final int arg0;
        final int arg1;
        final byte[] payload;

        AdbPacket(int command, int arg0, int arg1, byte[] payload) {
            this.command = command;
            this.arg0 = arg0;
            this.arg1 = arg1;
            this.payload = payload != null ? payload : new byte[0];
        }
    }

    @Override
    public ConnectOutcome connectAndAuthenticate(
            String host,
            int port,
            int timeoutMs,
            AdbKeyManager keyManager
    ) {
        disconnect();
        Socket rawSocket = new Socket();
        try {
            rawSocket.connect(new InetSocketAddress(host, port), timeoutMs);
            rawSocket.setSoTimeout(timeoutMs);
            activeSocket = rawSocket;
            activeIn = rawSocket.getInputStream();
            activeOut = rawSocket.getOutputStream();

            writePacket(activeOut, CMD_CNXN, ADB_VERSION, ADB_MAXDATA, CNXN_BANNER);
            boolean sentSignature = false;

            for (int step = 0; step < 4; step++) {
                AdbPacket response = readPacket(activeIn);
                if (response.command == CMD_CNXN) {
                    String banner = new String(response.payload, StandardCharsets.UTF_8).replace("\0", "").trim();
                    return ConnectOutcome.ok(banner);
                } else if (response.command == CMD_STLS) {
                    writePacket(activeOut, CMD_STLS, STLS_VERSION_MIN, 0, new byte[0]);
                    SSLSocketFactory sf = createMutualTlsFactory(keyManager);
                    SSLSocket tlsSocket = (SSLSocket) sf.createSocket(rawSocket, host, port, true);
                    tlsSocket.setUseClientMode(true);
                    tlsSocket.setSoTimeout(timeoutMs);
                    tlsSocket.startHandshake();
                    activeSocket = tlsSocket;
                    activeIn = tlsSocket.getInputStream();
                    activeOut = tlsSocket.getOutputStream();
                    // Read final CNXN after TLS mutual authentication
                    AdbPacket postTls = readPacket(activeIn);
                    if (postTls.command == CMD_CNXN) {
                        String banner = new String(postTls.payload, StandardCharsets.UTF_8).replace("\0", "").trim();
                        return ConnectOutcome.ok(banner);
                    }
                    return ConnectOutcome.authError(
                            "ADB_UNEXPECTED_POST_STLS",
                            "Unexpected ADB command after TLS upgrade: 0x" + Integer.toHexString(postTls.command)
                    );
                } else if (response.command == CMD_AUTH && response.arg0 == AUTH_TYPE_TOKEN) {
                    if (!sentSignature) {
                        byte[] signature = keyManager.signAuthToken(response.payload);
                        writePacket(activeOut, CMD_AUTH, AUTH_TYPE_SIGNATURE, 0, signature);
                        sentSignature = true;
                    } else {
                        byte[] pubLine = (keyManager.getAdbPublicKeyLine() + "\0").getBytes(StandardCharsets.UTF_8);
                        writePacket(activeOut, CMD_AUTH, AUTH_TYPE_RSAPUBLICKEY, 0, pubLine);
                    }
                } else {
                    return ConnectOutcome.failure(
                            "ADB_UNEXPECTED_PACKET",
                            "Unexpected packet 0x" + Integer.toHexString(response.command)
                    );
                }
            }
            return ConnectOutcome.authError("ADB_AUTH_LOOP", "Authentication did not complete within protocol steps.");
        } catch (SSLHandshakeException sslEx) {
            disconnect();
            return ConnectOutcome.authError(
                    "TLS_AUTH_REJECTED",
                    "ADB daemon rejected RidePilot TLS certificate (device not yet paired with this key)."
            );
        } catch (EOFException eof) {
            disconnect();
            return ConnectOutcome.authError(
                    "ADB_PEER_CLOSED",
                    "ADB closed connection during handshake (authorization declined or expired)."
            );
        } catch (SocketTimeoutException timeoutEx) {
            disconnect();
            return ConnectOutcome.failure(
                    "ADB_TIMEOUT",
                    "Timed out after " + timeoutMs + " ms communicating with " + host + ":" + port
            );
        } catch (Throwable t) {
            disconnect();
            return ConnectOutcome.failure("ADB_CONNECT_ERROR", t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName());
        }
    }

    @Override
    public PairingProbeOutcome probePairingEndpoint(
            String host,
            int port,
            int timeoutMs,
            AdbKeyManager keyManager
    ) {
        // Android 11+ _adb-tls-pairing._tcp uses TLS 1.3 + RFC 5705 exportKeyingMaterial("adb-label\0")
        // + SPAKE2 P-256 key exchange. Standard Android SDK javax.net.ssl.SSLSocket does not expose
        // RFC 5705 key-material export without Conscrypt/BoringSSL native bindings.
        Socket probe = new Socket();
        try {
            probe.connect(new InetSocketAddress(host, port), timeoutMs);
            return new PairingProbeOutcome(
                    true,
                    false,
                    "SPAKE2_EXPORTER_UNAVAILABLE",
                    "Pairing port " + host + ":" + port + " is reachable, but standard Android SDK SSLSocket does not expose RFC 5705 exportKeyingMaterial required by ADB SPAKE2 pairing. Pair via Android Developer Options or PC `adb pair`."
            );
        } catch (SocketTimeoutException e) {
            return new PairingProbeOutcome(
                    false,
                    false,
                    "PAIRING_TIMEOUT",
                    "Timed out connecting to pairing endpoint " + host + ":" + port
            );
        } catch (Throwable t) {
            return new PairingProbeOutcome(
                    false,
                    false,
                    "PAIRING_UNREACHABLE",
                    "Could not reach pairing endpoint " + host + ":" + port + ": " + t.getMessage()
            );
        } finally {
            try {
                probe.close();
            } catch (IOException ignored) {
            }
        }
    }

    @Override
    public boolean isConnectionAlive() {
        Socket s = activeSocket;
        return s != null && s.isConnected() && !s.isClosed();
    }

    @Override
    public void disconnect() {
        Socket s = activeSocket;
        activeSocket = null;
        activeIn = null;
        activeOut = null;
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static SSLSocketFactory createMutualTlsFactory(AdbKeyManager keyManager)
            throws NoSuchAlgorithmException, KeyManagementException {
        SSLContext ctx;
        try {
            ctx = SSLContext.getInstance("TLSv1.3");
        } catch (NoSuchAlgorithmException e) {
            ctx = SSLContext.getInstance("TLS");
        }
        KeyManager km = new X509ExtendedKeyManager() {
            private final String alias = "ridepilot-adb";

            @Override
            public String[] getClientAliases(String keyType, Principal[] issuers) {
                return new String[]{alias};
            }

            @Override
            public String chooseClientAlias(String[] keyType, Principal[] issuers, Socket socket) {
                return alias;
            }

            @Override
            public String[] getServerAliases(String keyType, Principal[] issuers) {
                return null;
            }

            @Override
            public String chooseServerAlias(String keyType, Principal[] issuers, Socket socket) {
                return null;
            }

            @Override
            public X509Certificate[] getCertificateChain(String a) {
                return new X509Certificate[]{keyManager.getCertificate()};
            }

            @Override
            public PrivateKey getPrivateKey(String a) {
                return keyManager.getPrivateKey();
            }
        };
        TrustManager tm = new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) {
                // Local adbd uses ephemeral/self-signed peer certificate during STLS handshake
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
        ctx.init(new KeyManager[]{km}, new TrustManager[]{tm}, new SecureRandom());
        return ctx.getSocketFactory();
    }

    private static void writePacket(OutputStream out, int cmd, int arg0, int arg1, byte[] payload)
            throws IOException {
        int crc = 0;
        for (byte b : payload) {
            crc += (b & 0xFF);
        }
        ByteBuffer hdr = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        hdr.putInt(cmd);
        hdr.putInt(arg0);
        hdr.putInt(arg1);
        hdr.putInt(payload.length);
        hdr.putInt(crc);
        hdr.putInt(cmd ^ 0xFFFFFFFF);
        out.write(hdr.array());
        if (payload.length > 0) {
            out.write(payload);
        }
        out.flush();
    }

    private static AdbPacket readPacket(InputStream in) throws IOException {
        DataInputStream dis = new DataInputStream(in);
        byte[] hdrBytes = new byte[24];
        dis.readFully(hdrBytes);
        ByteBuffer hdr = ByteBuffer.wrap(hdrBytes).order(ByteOrder.LITTLE_ENDIAN);
        int cmd = hdr.getInt();
        int arg0 = hdr.getInt();
        int arg1 = hdr.getInt();
        int len = hdr.getInt();
        hdr.getInt(); // crc
        int magic = hdr.getInt();
        if (magic != (cmd ^ 0xFFFFFFFF)) {
            throw new IOException("Invalid ADB packet magic header.");
        }
        if (len < 0 || len > ADB_MAXDATA) {
            throw new IOException("Invalid ADB payload length: " + len);
        }
        byte[] payload = new byte[len];
        if (len > 0) {
            dis.readFully(payload);
        }
        return new AdbPacket(cmd, arg0, arg1, payload);
    }
}
