package com.aghakocholo.client;

import java.net.*;
import java.util.*;
import org.json.*;

/** Share link -> Xray config. */
final class Conf {
    static String b64(String s) {
        s = s.trim().replace('-', '+').replace('_', '/').replaceAll("[\\s=]", "");
        while (s.length() % 4 != 0) s += "=";
        return new String(Base64.getDecoder().decode(s));
    }
    static String dec(String s) {
        try { return URLDecoder.decode(s.replace("+", "%2B"), "UTF-8"); } catch (Exception e) { return s; }
    }
    static JSONObject o(Object... kv) throws JSONException {
        JSONObject j = new JSONObject();
        for (int i = 0; i < kv.length; i += 2) j.put((String) kv[i], kv[i + 1]);
        return j;
    }
    static JSONArray a(Object... v) { JSONArray j = new JSONArray(); for (Object x : v) j.put(x); return j; }

    static String name(String link) {
        try {
            if (link.startsWith("vmess://")) return new JSONObject(b64(link.substring(8))).optString("ps", "VMess");
        } catch (Exception ignored) {}
        int i = link.indexOf('#');
        return i < 0 ? link.substring(0, link.indexOf(':')) : dec(link.substring(i + 1));
    }

    static JSONObject outbound(String link) throws Exception {
        String scheme = link.substring(0, link.indexOf("://")).toLowerCase(Locale.ROOT);
        String body = link.substring(scheme.length() + 3).split("#")[0];
        Map<String, String> q = new HashMap<>();
        if (scheme.equals("vmess")) {
            JSONObject v = new JSONObject(b64(body));
            for (String[] m : new String[][]{{"net","type"},{"tls","security"},{"host","host"},{"path","path"},{"sni","sni"},{"alpn","alpn"},{"fp","fp"},{"type","headerType"}})
                q.put(m[1], v.optString(m[0]));
            q.put("serviceName", v.optString("path"));
            return o("tag", "proxy", "protocol", "vmess", "settings", o("address", v.getString("add"), "port", v.optInt("port"),
                    "id", v.getString("id"), "security", v.optString("scy", "auto")), "streamSettings", stream(q, v.getString("add")));
        }
        if (scheme.equals("ss") && !body.contains("@")) body = b64(body.split("\\?")[0]);
        int at = body.lastIndexOf('@');
        String user = at < 0 ? "" : body.substring(0, at), rest = body.substring(at + 1);
        URI u = new URI("x://" + rest.replace(" ", "%20").replace("|", "%7C"));
        String host = u.getHost().replace("[", "").replace("]", "");
        int port = u.getPort();
        if (u.getRawQuery() != null) for (String p : u.getRawQuery().split("&")) {
            int e = p.indexOf('=');
            if (e > 0) q.put(p.substring(0, e), dec(p.substring(e + 1)));
        }
        user = dec(user);
        JSONObject server = o("address", host, "port", port), out = o("tag", "proxy");
        switch (scheme) {
            case "vless":
                server.put("id", user).put("encryption", q.getOrDefault("encryption", "none")).put("flow", q.getOrDefault("flow", ""));
                return out.put("protocol", "vless").put("settings", server).put("streamSettings", stream(q, host));
            case "trojan":
                q.putIfAbsent("security", "tls");
                return out.put("protocol", "trojan").put("settings", server.put("password", user)).put("streamSettings", stream(q, host));
            case "ss":
                if (q.containsKey("plugin")) throw new Exception("plugin unsupported");
                String[] mp = (user.contains(":") ? user : b64(user)).split(":", 2);
                return out.put("protocol", "shadowsocks").put("settings", server.put("method", mp[0]).put("password", mp[1]));
            case "socks": case "http":
                if (!user.isEmpty()) {
                    String[] up = (user.contains(":") ? user : b64(user)).split(":", 2);
                    server.put("user", up[0]).put("pass", up.length > 1 ? up[1] : "");
                }
                return out.put("protocol", scheme).put("settings", server);
            case "wireguard": case "wg":
                JSONArray local = new JSONArray(), res = new JSONArray();
                for (String s : q.getOrDefault("address", "172.16.0.2/32").split(",")) local.put(s.trim());
                JSONObject wg = o("secretKey", user, "address", local, "mtu", Integer.parseInt(q.getOrDefault("mtu", "1280")),
                        "peers", a(o("publicKey", q.get("publickey"), "endpoint", (host.contains(":") ? "[" + host + "]" : host) + ":" + port)));
                if (q.containsKey("reserved")) { for (String s : q.get("reserved").split(",")) res.put(Integer.parseInt(s.trim())); wg.put("reserved", res); }
                return out.put("protocol", "wireguard").put("settings", wg);
            case "hysteria2": case "hy2":
                if (q.containsKey("obfs")) throw new Exception("obfs unsupported");
                return out.put("protocol", "hysteria").put("settings", o("version", 2, "address", host, "port", port))
                        .put("streamSettings", o("network", "hysteria", "hysteriaSettings", o("version", 2, "auth", user),
                                "security", "tls", "tlsSettings", o("serverName", q.getOrDefault("sni", host), "alpn", a("h3"))));
            default: throw new Exception("unsupported: " + scheme);
        }
    }

    static JSONObject stream(Map<String, String> q, String addr) throws Exception {
        String net = q.getOrDefault("type", "tcp"), sec = q.getOrDefault("security", "none");
        if (net.isEmpty() || net.equals("raw")) net = "tcp";
        String host = q.getOrDefault("host", ""), path = q.getOrDefault("path", "/");
        String sni = q.getOrDefault("sni", "");
        if (sni.isEmpty()) sni = host.isEmpty() ? addr : host.split(",")[0];
        JSONObject s = o("network", net);
        switch (net) {
            case "ws": s.put("wsSettings", o("path", path, "host", host)); break;
            case "httpupgrade": s.put("httpupgradeSettings", o("path", path, "host", host)); break;
            case "xhttp": case "splithttp":
                JSONObject x = o("path", path, "host", host, "mode", q.getOrDefault("mode", "auto"));
                if (q.containsKey("extra")) x.put("extra", new JSONObject(q.get("extra")));
                s.put("xhttpSettings", x); break;
            case "grpc": s.put("grpcSettings", o("serviceName", q.getOrDefault("serviceName", ""), "multiMode", "multi".equals(q.get("mode")))); break;
            case "tcp":
                if ("http".equals(q.get("headerType")))
                    s.put("tcpSettings", o("header", o("type", "http", "request", o("path", a(path), "headers", o("Host", a((Object[]) host.split(",")))))));
                break;
            default: throw new Exception("unsupported transport: " + net);
        }
        String fp = q.getOrDefault("fp", "");
        if (fp.isEmpty()) fp = "chrome";
        if (sec.equals("tls")) {
            JSONObject t = o("serverName", sni, "fingerprint", fp);
            String alpn = q.getOrDefault("alpn", "");
            if (!alpn.isEmpty()) t.put("alpn", a((Object[]) alpn.split(",")));
            s.put("security", "tls").put("tlsSettings", t);
        } else if (sec.equals("reality"))
            s.put("security", "reality").put("realitySettings", o("serverName", sni, "fingerprint", fp,
                    "publicKey", q.get("pbk"), "shortId", q.getOrDefault("sid", ""), "spiderX", q.getOrDefault("spx", "")));
        return s;
    }

    /** socksUser == null: delay test config. */
    static String full(String link, boolean adblock, String socksUser, String socksPass) throws Exception {
        JSONObject cfg = o("log", o("loglevel", "warning"), "outbounds", a(outbound(link),
                o("tag", "direct", "protocol", "freedom"), o("tag", "block", "protocol", "blackhole"), o("tag", "dns-out", "protocol", "dns")));
        if (socksUser == null) return cfg.toString();
        JSONObject sniff = o("enabled", true, "destOverride", a("http", "tls", "quic"), "routeOnly", true);
        cfg.put("inbounds", a(o("tag", "tun", "protocol", "tun", "settings", o("name", "xray0", "MTU", 1500), "sniffing", sniff),
                o("tag", "local", "listen", "127.0.0.1", "port", 10808, "protocol", "socks",
                        "settings", o("auth", "password", "accounts", a(o("user", socksUser, "pass", socksPass))))));
        JSONArray rules = a(o("type", "field", "inboundTag", a("tun"), "port", "53", "outboundTag", "dns-out"),
                o("type", "field", "ip", a("geoip:private"), "outboundTag", "direct"));
        if (adblock) rules.put(o("type", "field", "domain", a("geosite:category-ads-all"), "outboundTag", "block"));
        cfg.put("routing", o("domainStrategy", "AsIs", "rules", rules));
        cfg.put("dns", o("queryStrategy", "UseIPv4", "servers", a(adblock ? "https://dns.adguard-dns.com/dns-query" : "https://1.1.1.1/dns-query", "8.8.8.8")));
        return cfg.toString();
    }
}
