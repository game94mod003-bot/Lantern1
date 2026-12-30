package com.aghakocholo.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.*;

/** Public IP + country, directly or through the local SOCKS5 inbound (own handshake, no platform proxy quirks). */
final class Net {
    static Socket socks(String host, int port, int socksPort, String user, String pass) throws IOException {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress("127.0.0.1", socksPort), 4000);
            s.setSoTimeout(9000);
            DataInputStream in = new DataInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();
            out.write(new byte[]{5, 1, 2});
            if (in.readUnsignedByte() != 5 || in.readUnsignedByte() != 2) throw new IOException("socks method");
            byte[] u = user.getBytes(StandardCharsets.UTF_8), p = pass.getBytes(StandardCharsets.UTF_8), h = host.getBytes(StandardCharsets.UTF_8);
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            b.write(1); b.write(u.length); b.write(u); b.write(p.length); b.write(p);
            out.write(b.toByteArray());
            in.readUnsignedByte();
            if (in.readUnsignedByte() != 0) throw new IOException("socks auth");
            b.reset();
            b.write(new byte[]{5, 1, 0, 3}); b.write(h.length); b.write(h); b.write(port >> 8); b.write(port);
            out.write(b.toByteArray());
            byte[] head = new byte[4];
            in.readFully(head);
            if (head[1] != 0) throw new IOException("socks connect " + head[1]);
            int len = head[3] == 1 ? 4 : head[3] == 4 ? 16 : in.readUnsignedByte();
            in.readFully(new byte[len + 2]);
            return s;
        } catch (IOException e) { s.close(); throw e; }
    }

    static String https(String host, String path, int socksPort, String user, String pass) throws IOException {
        Socket raw = socksPort > 0 ? socks(host, 443, socksPort, user, pass) : new Socket();
        try (Socket r = raw) {
            if (socksPort <= 0) r.connect(new InetSocketAddress(host, 443), 7000);
            r.setSoTimeout(9000);
            SSLSocket tls = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(r, host, 443, true);
            SSLParameters sp = tls.getSSLParameters();
            sp.setEndpointIdentificationAlgorithm("HTTPS"); // verify the certificate name
            tls.setSSLParameters(sp);
            tls.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nConnection: close\r\nHost: " + host + "\r\nUser-Agent: AghaKocholo\r\n\r\n").getBytes());
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; o.size() < 65536 && (n = tls.getInputStream().read(buf)) > 0; ) o.write(buf, 0, n);
            String res = o.toString("UTF-8");
            if (!res.startsWith("HTTP/1.") || !res.split("\r\n", 2)[0].contains(" 200")) throw new IOException("bad response");
            return res.substring(res.indexOf("\r\n\r\n") + 4);
        }
    }

    private static String field(String body, String regex) throws IOException {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(regex).matcher(body);
        if (!m.find()) throw new IOException("no " + regex);
        return m.group(1);
    }

    /** {ip, countryCode}; tries two services. */
    static String[] ip(int socksPort, String user, String pass) throws IOException {
        try {
            String t = https("www.cloudflare.com", "/cdn-cgi/trace", socksPort, user, pass);
            return new String[]{field(t, "(?m)^ip=(.+)$").trim(), field(t, "(?m)^loc=([A-Z]{2})")};
        } catch (IOException e) {
            String t = https("api.country.is", "/", socksPort, user, pass);
            return new String[]{field(t, "\"ip\"\\s*:\\s*\"([^\"]+)\""), field(t, "\"country\"\\s*:\\s*\"([A-Z]{2})\"")};
        }
    }
}
