package com.interlayernoise.samdashboard;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.SecureRandom;
import java.util.Hashtable;
import java.util.Locale;
import java.util.Vector;
import java.util.zip.GZIPInputStream;

import sam.bc.tls.AlertDescription;
import sam.bc.tls.CertificateRequest;
import sam.bc.tls.CipherSuite;
import sam.bc.tls.DefaultTlsClient;
import sam.bc.tls.NameType;
import sam.bc.tls.ProtocolVersion;
import sam.bc.tls.ServerName;
import sam.bc.tls.TlsAuthentication;
import sam.bc.tls.TlsClientProtocol;
import sam.bc.tls.TlsCredentials;
import sam.bc.tls.TlsFatalAlert;
import sam.bc.tls.TlsFatalAlertReceived;
import sam.bc.tls.TlsServerCertificate;
import sam.bc.tls.TlsUtils;
import sam.bc.tls.crypto.impl.bc.BcTlsCrypto;

/**
 * Tiny HTTPS/1.1 GET client for Android 2.3 (API 10).
 *
 * Android 2.3 cannot speak TLS 1.2, so the handshake is done with BouncyCastle
 * (bctls + bcprov), repackaged under sam.bc.* by tools/relocate_bc.py so it
 * does not clash with the old org.bouncycastle shipped in the Android 2.3
 * boot classpath.
 *
 * Only plain HTTP/1.1 GET is supported. Connections are kept alive so several
 * JSON requests to the same host (Yahoo Finance) share one handshake.
 *
 * Certificate chains are not verified: the app only reads public read-only
 * JSON (weather, exchange rates, index quotes, crypto tickers). Android 2.3's
 * system CA store is too old for Let's Encrypt-style chains anyway.
 *
 * v1.4 (Dalvik JIT bad_record_mac(20)):
 *  - The app manifest now sets android:vmSafeMode="true" (see
 *    AndroidManifest.xml), which disables the buggy Android 2.3 Dalvik JIT for
 *    this app, so BouncyCastle's table-driven GHASH/GCM is no longer
 *    miscompiled once it gets hot.
 *  - On top of that, hosts verified to accept AES-128-CBC are served over
 *    TLS_ECDHE_*_WITH_AES_128_CBC_* first (CBC never touches GHASH/GCM at all
 *    and is cheap on a 2013 CPU). If the server rejects CBC with a handshake
 *    alert, connect() automatically falls back to AES-128-GCM.
 *  - A retryable TLS alert (internal_error(80) or bad_record_mac(20)) is
 *    retried at most once (2 attempts total instead of v1.3's 3).
 */
public final class TlsHttpClient {

    public static final String USER_AGENT =
            "Mozilla/5.0 (Linux; U; Android 2.3.3; ko-kr) samDashboard/1.0";

    /**
     * TLS 1.2 cipher suites offered FIRST by default: only AES-128-GCM-SHA256.
     *
     * v1.2 fix: on the 2013 Kyobo sam the AES-128-GCM-SHA256 suites work
     * (Yahoo = ECDHE-ECDSA-AES128-GCM-SHA256, Upbit/Binance =
     * ECDHE-RSA-AES128-GCM-SHA256) but AES-256-GCM-SHA384 failed. nginx at
     * api.alternative.me has server-side cipher preference enabled, so as long
     * as AES-256-GCM-SHA384 is anywhere in the ClientHello list the server
     * picks it no matter what order the client uses. Offering ONLY the 128-GCM
     * suites makes api.alternative.me choose ECDHE-RSA-AES128-GCM-SHA256
     * (verified with openssl s_client and the sam TLS client).
     */
    static final int[] GCM128_CIPHER_SUITES = new int[] {
            CipherSuite.TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256,
            CipherSuite.TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256,
    };

    /**
     * AES-128-CBC suites (v1.4): no GHASH/GCM lookup tables at all.
     *
     * Live probe 2026-12-26 with this same BouncyCastle 1.77 client (TLS 1.2):
     *  - query1.finance.yahoo.com : CBC rejected (handshake_failure); 128-GCM/ECDSA works
     *  - api.upbit.com            : CBC rejected (handshake_failure); 128-GCM/RSA works
     *  - data-api.binance.vision  : ECDHE-RSA-AES128-CBC-SHA256 accepted -> CBC first
     *  - api.alternative.me       : ECDHE-RSA-AES128-CBC-SHA256 accepted at the moment,
     *                               but kept on 128-GCM (v1.2/v1.3 verified path); CBC
     *                               is its fallback
     * AES-256-GCM-SHA384 is never offered (it failed on the real sam in v1.1/v1.2).
     */
    static final int[] CBC128_CIPHER_SUITES = new int[] {
            CipherSuite.TLS_ECDHE_ECDSA_WITH_AES_128_CBC_SHA256,
            CipherSuite.TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA256,
            CipherSuite.TLS_ECDHE_ECDSA_WITH_AES_128_CBC_SHA,
            CipherSuite.TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA,
    };

    /** Old name kept: the AES-128-GCM list offered first for GCM-only hosts. */
    static final int[] PREFERRED_CIPHER_SUITES = GCM128_CIPHER_SUITES;

    /**
     * Fallback list, tried only when the server rejects every preferred suite
     * with a TLS alert: the other family (CBC hosts fall back to 128-GCM,
     * GCM hosts fall back to 128-CBC).
     */
    static final int[] FALLBACK_CIPHER_SUITES = CBC128_CIPHER_SUITES;

    /** True for hosts verified to accept TLS_ECDHE_*_WITH_AES_128_CBC_SHA(256). */
    static boolean prefersCbc(String host) {
        if (host == null) {
            return false;
        }
        String h = host.toLowerCase(Locale.US);
        return h.equals("data-api.binance.vision") || h.endsWith(".binance.vision");
    }

    static int[] preferredSuitesFor(String host) {
        return prefersCbc(host) ? CBC128_CIPHER_SUITES : GCM128_CIPHER_SUITES;
    }

    static int[] fallbackSuitesFor(String host) {
        return prefersCbc(host) ? GCM128_CIPHER_SUITES : CBC128_CIPHER_SUITES;
    }

    /**
     * One SecureRandom for the whole process, shared by every handshake.
     *
     * v1.3: v1.2 created {@code new SecureRandom()} inside every SamTlsClient,
     * i.e. once per connection (up to 8 per refresh). On Android 2.3 the default
     * SHA1PRNG provider seeds a new instance on first use, so re-creating it for
     * every handshake costs entropy/CPU each time. One shared instance keeps the
     * handshake setup fast and identical across connections. It is seeded once
     * from /dev/urandom (best effort) instead of relying on the old provider's
     * lazy seeding alone.
     */
    private static final SecureRandom SHARED_RANDOM = createSharedRandom();

    private static SecureRandom createSharedRandom() {
        SecureRandom r = new SecureRandom();
        java.io.FileInputStream in = null;
        try {
            byte[] seed = new byte[32];
            in = new java.io.FileInputStream("/dev/urandom");
            int off = 0;
            while (off < seed.length) {
                int n = in.read(seed, off, seed.length - off);
                if (n <= 0) {
                    break;
                }
                off += n;
            }
            if (off > 0) {
                r.setSeed(seed);
            }
        } catch (Throwable ignore) {
            // /dev/urandom unavailable: fall back to the platform default seeding.
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignore) {
                    // ignore
                }
            }
        }
        return r;
    }

    static SecureRandom sharedRandom() {
        return SHARED_RANDOM;
    }

    private final String host;
    private final int port;
    private final int timeoutMs;
    private final int[] preferredCipherSuites;
    private final int[] fallbackCipherSuites;

    /**
     * v1.4: how many retryable-alert retries one client instance may spend.
     * internal_error(80) and bad_record_mac(20) are retried at most ONCE
     * (2 attempts total). v1.3 allowed 2 retries (3 attempts), which is what
     * dragged a refresh on for minutes.
     */
    static final int MAX_ALERT_RETRIES = 1;
    private int alertRetriesLeft = MAX_ALERT_RETRIES;

    private Socket socket;
    private TlsClientProtocol protocol;
    private InputStream in;
    private OutputStream out;

    /** v1.4: cipher suite negotiated on the current/last connection (-1 = none). */
    private volatile int negotiatedCipherSuite = -1;

    private final byte[] buf = new byte[8192];
    private int bufPos;
    private int bufLen;

    public TlsHttpClient(String host, int port, int timeoutMs) {
        this(host, port, timeoutMs, preferredSuitesFor(host), fallbackSuitesFor(host));
    }

    /** Tests / callers can override the suite lists (package-private). */
    TlsHttpClient(String host, int port, int timeoutMs,
            int[] preferredCipherSuites, int[] fallbackCipherSuites) {
        this.host = host;
        this.port = port;
        this.timeoutMs = timeoutMs;
        this.preferredCipherSuites = preferredCipherSuites;
        this.fallbackCipherSuites = fallbackCipherSuites;
    }

    public static String getOnce(String url, int timeoutMs) throws IOException {
        // url: https://host[:port]/path?query  (plain http is handled by Http.java)
        String rest = url;
        if (rest.startsWith("https://")) {
            rest = rest.substring("https://".length());
        }
        int slash = rest.indexOf('/');
        String authority = slash < 0 ? rest : rest.substring(0, slash);
        String path = slash < 0 ? "/" : rest.substring(slash);
        String hostName = authority;
        int port = 443;
        int colon = authority.lastIndexOf(':');
        if (colon >= 0) {
            hostName = authority.substring(0, colon);
            try {
                port = Integer.parseInt(authority.substring(colon + 1));
            } catch (NumberFormatException e) {
                port = 443;
            }
        }
        TlsHttpClient client = new TlsHttpClient(hostName, port, timeoutMs);
        try {
            return client.get(path);
        } finally {
            client.close();
        }
    }

    /** GET a path on the already-configured host. Returns the body for HTTP 200. */
    public synchronized String get(String pathAndQuery) throws IOException {
        boolean reused = (protocol != null);
        while (true) {
            try {
                if (!reused) {
                    connect();
                }
                return request(pathAndQuery);
            } catch (HttpStatusException e) {
                throw e;
            } catch (IOException e) {
                close();
                boolean retryable = isRetryableAlert(e);
                // A reused keep-alive connection may simply have been closed by
                // the server: always reconnect once in that case.
                // For internal_error(80) / bad_record_mac(20) (v1.4) retry once
                // on a fresh socket while the per-client retry budget lasts.
                if (retryable) {
                    if (alertRetriesLeft <= 0) {
                        throw e;
                    }
                    alertRetriesLeft--;
                } else if (!reused) {
                    throw e;
                }
                reused = false;
            }
        }
    }

    /** TLS cipher suite id negotiated on the current/last connection (-1 if none). */
    int negotiatedCipherSuite() {
        return negotiatedCipherSuite;
    }

    public synchronized void close() {
        if (protocol != null) {
            try {
                protocol.close();
            } catch (Exception ignore) {
                // closing is best effort
            }
        }
        if (socket != null) {
            try {
                socket.close();
            } catch (Exception ignore) {
                // closing is best effort
            }
        }
        protocol = null;
        socket = null;
        in = null;
        out = null;
        bufPos = 0;
        bufLen = 0;
    }

    private void connect() throws IOException {
        try {
            connectWith(preferredCipherSuites);
        } catch (IOException e) {
            if (!isCipherRejection(e) || !hasFallbackList()) {
                throw e;
            }
            // The server rejected every preferred suite with a TLS alert:
            // retry once with the wider fallback list.
            close();
            connectWith(fallbackCipherSuites);
        }
    }

    private boolean hasFallbackList() {
        return fallbackCipherSuites != null
                && fallbackCipherSuites.length > 0
                && fallbackCipherSuites != preferredCipherSuites;
    }

    /**
     * True for the two TLS alerts worth one fresh-connection retry:
     *  - internal_error(80): a client-side RuntimeException inside BouncyCastle
     *    (or an internal_error alert sent by the server)
     *  - bad_record_mac(20): the peer rejected our record MAC - on the 2013 sam
     *    this was the Dalvik JIT corrupting the GHASH/GCM tag (v1.3 screenshot)
     */
    static boolean isRetryableAlert(IOException e) {
        short d = alertDescription(e);
        return d == AlertDescription.internal_error || d == AlertDescription.bad_record_mac;
    }

    /** Kept from v1.3: true for internal_error(80) only. */
    static boolean isInternalError(IOException e) {
        return alertDescription(e) == AlertDescription.internal_error;
    }

    private static short alertDescription(IOException e) {
        if (e instanceof TlsFatalAlert) {
            return ((TlsFatalAlert) e).getAlertDescription();
        }
        if (e instanceof TlsFatalAlertReceived) {
            return ((TlsFatalAlertReceived) e).getAlertDescription();
        }
        return -1;
    }

    private void connectWith(int[] cipherSuites) throws IOException {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            s.setSoTimeout(timeoutMs);
            TlsClientProtocol p = new TlsClientProtocol(s.getInputStream(), s.getOutputStream());
            negotiatedCipherSuite = -1;
            p.connect(new SamTlsClient(this, host, cipherSuites));
            socket = s;
            protocol = p;
            in = p.getInputStream();
            out = p.getOutputStream();
            bufPos = 0;
            bufLen = 0;
        } catch (IOException e) {
            try {
                s.close();
            } catch (Exception ignore) {
                // ignore
            }
            throw e;
        }
    }

    /** True when {@code e} is a TLS alert that usually means "no usable cipher suite". */
    private static boolean isCipherRejection(IOException e) {
        short d = -1;
        if (e instanceof TlsFatalAlertReceived) {
            d = ((TlsFatalAlertReceived) e).getAlertDescription();
        } else if (e instanceof TlsFatalAlert) {
            d = ((TlsFatalAlert) e).getAlertDescription();
        } else {
            return false;
        }
        return d == AlertDescription.handshake_failure
                || d == AlertDescription.insufficient_security
                || d == AlertDescription.illegal_parameter
                || d == AlertDescription.protocol_version;
    }

    private String request(String pathAndQuery) throws IOException {
        String req = "GET " + pathAndQuery + " HTTP/1.1\r\n"
                + "Host: " + host + "\r\n"
                + "User-Agent: " + USER_AGENT + "\r\n"
                + "Accept: application/json, text/plain, */*\r\n"
                + "Accept-Encoding: identity\r\n"
                + "Connection: keep-alive\r\n"
                + "\r\n";
        try {
            out.write(req.getBytes("ISO-8859-1"));
            out.flush();
        } catch (UnsupportedEncodingException e) {
            throw new IOException(e.toString());
        }
        return readResponse(pathAndQuery);
    }

    private String readResponse(String pathAndQuery) throws IOException {
        String statusLine = readLine();
        if (statusLine == null || statusLine.length() == 0) {
            throw new IOException("empty HTTP response");
        }
        String[] parts = statusLine.split(" ");
        int code = 0;
        if (parts.length >= 2) {
            try {
                code = Integer.parseInt(parts[1].trim());
            } catch (NumberFormatException e) {
                code = 0;
            }
        }
        if (code == 0) {
            throw new IOException("bad status line: " + statusLine);
        }
        boolean http10 = statusLine.startsWith("HTTP/1.0");

        Hashtable headers = new Hashtable();
        String line;
        while ((line = readLine()) != null && line.length() > 0) {
            int colon = line.indexOf(':');
            if (colon > 0) {
                String key = line.substring(0, colon).trim().toLowerCase(Locale.US);
                String value = line.substring(colon + 1).trim();
                headers.put(key, value);
            }
        }

        String conn = (String) headers.get("connection");
        boolean keepAlive = !http10;
        if (conn != null) {
            String c = conn.toLowerCase(Locale.US);
            if (c.indexOf("close") >= 0) {
                keepAlive = false;
            } else if (c.indexOf("keep-alive") >= 0) {
                keepAlive = true;
            }
        }

        byte[] body;
        String te = (String) headers.get("transfer-encoding");
        if (te != null && te.toLowerCase(Locale.US).indexOf("chunked") >= 0) {
            body = readChunked();
        } else {
            long contentLength = -1;
            String cl = (String) headers.get("content-length");
            if (cl != null) {
                try {
                    contentLength = Long.parseLong(cl.trim());
                } catch (NumberFormatException e) {
                    contentLength = -1;
                }
            }
            if (contentLength >= 0 && contentLength < 8 * 1024 * 1024) {
                body = readFixed((int) contentLength);
            } else {
                body = readToEof();
                keepAlive = false;
            }
        }

        String encoding = (String) headers.get("content-encoding");
        if (encoding != null && encoding.toLowerCase(Locale.US).indexOf("gzip") >= 0) {
            body = gunzip(body);
        }

        if (!keepAlive) {
            close();
        }

        if (code != 200) {
            throw new HttpStatusException(code, "HTTP " + code + " for " + pathAndQuery);
        }
        return new String(body, "UTF-8");
    }

    private int readByte() throws IOException {
        if (bufPos >= bufLen) {
            int n = in.read(buf, 0, buf.length);
            if (n <= 0) {
                return -1;
            }
            bufPos = 0;
            bufLen = n;
        }
        return buf[bufPos++] & 0xFF;
    }

    private String readLine() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = readByte()) != -1) {
            if (c == '\n') {
                break;
            }
            if (c != '\r') {
                b.write(c);
            }
        }
        if (c == -1 && b.size() == 0) {
            return null;
        }
        try {
            return new String(b.toByteArray(), "ISO-8859-1");
        } catch (UnsupportedEncodingException e) {
            throw new IOException(e.toString());
        }
    }

    private byte[] readFixed(int length) throws IOException {
        byte[] result = new byte[length];
        int off = 0;
        int avail = bufLen - bufPos;
        if (avail > 0) {
            int take = Math.min(avail, length);
            System.arraycopy(buf, bufPos, result, 0, take);
            bufPos += take;
            off = take;
        }
        while (off < length) {
            int n = in.read(result, off, length - off);
            if (n <= 0) {
                throw new IOException("unexpected end of stream (wanted " + length + " bytes)");
            }
            off += n;
        }
        return result;
    }

    private byte[] readToEof() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int avail = bufLen - bufPos;
        if (avail > 0) {
            b.write(buf, bufPos, avail);
            bufPos = bufLen;
        }
        byte[] tmp = new byte[4096];
        int n;
        while ((n = in.read(tmp, 0, tmp.length)) > 0) {
            b.write(tmp, 0, n);
        }
        return b.toByteArray();
    }

    private byte[] readChunked() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        while (true) {
            String line = readLine();
            if (line == null) {
                throw new IOException("chunked: premature end");
            }
            int semi = line.indexOf(';');
            if (semi >= 0) {
                line = line.substring(0, semi);
            }
            line = line.trim();
            if (line.length() == 0) {
                continue;
            }
            int size;
            try {
                size = Integer.parseInt(line, 16);
            } catch (NumberFormatException e) {
                throw new IOException("chunked: bad size '" + line + "'");
            }
            if (size == 0) {
                String trailer;
                while ((trailer = readLine()) != null && trailer.length() > 0) {
                    // skip trailers
                }
                break;
            }
            if (size > 4 * 1024 * 1024) {
                throw new IOException("chunked: chunk too large");
            }
            b.write(readFixed(size));
            readLine(); // trailing CRLF
        }
        return b.toByteArray();
    }

    private static byte[] gunzip(byte[] data) throws IOException {
        GZIPInputStream gz = new GZIPInputStream(new java.io.ByteArrayInputStream(data));
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] tmp = new byte[4096];
        int n;
        try {
            while ((n = gz.read(tmp, 0, tmp.length)) > 0) {
                b.write(tmp, 0, n);
            }
        } finally {
            try {
                gz.close();
            } catch (IOException ignore) {
                // ignore
            }
        }
        return b.toByteArray();
    }

    static final class HttpStatusException extends IOException {
        private static final long serialVersionUID = 1L;
        final int code;

        HttpStatusException(int code, String message) {
            super(message);
            this.code = code;
        }
    }

    /**
     * TLS 1.2 client with no chain verification (public read-only JSON only).
     */
    static final class SamTlsClient extends DefaultTlsClient {
        private final TlsHttpClient owner;
        private final String host;
        private final int[] cipherSuites;

        SamTlsClient(TlsHttpClient owner, String host, int[] cipherSuites) {
            super(new BcTlsCrypto(sharedRandom()));
            this.owner = owner;
            this.host = host;
            this.cipherSuites = cipherSuites;
        }

        public void notifySelectedCipherSuite(int cipherSuite) {
            owner.negotiatedCipherSuite = cipherSuite;
        }

        public ProtocolVersion[] getProtocolVersions() {
            return new ProtocolVersion[] { ProtocolVersion.TLSv12 };
        }

        protected int[] getSupportedCipherSuites() {
            return TlsUtils.getSupportedCipherSuites(getCrypto(), cipherSuites);
        }

        protected Vector getSNIServerNames() {
            Vector names = new Vector();
            try {
                names.addElement(new ServerName(NameType.host_name, host.getBytes("US-ASCII")));
            } catch (UnsupportedEncodingException e) {
                // host names are ASCII; ignore
            }
            return names;
        }

        public TlsAuthentication getAuthentication() throws IOException {
            return new TlsAuthentication() {
                public void notifyServerCertificate(TlsServerCertificate serverCertificate)
                        throws IOException {
                    // No-op: public read-only endpoints.
                }

                public TlsCredentials getClientCredentials(CertificateRequest certificateRequest)
                        throws IOException {
                    return null;
                }
            };
        }
    }
}
