package com.aghakocholo.client;
import android.net.Uri; import android.util.Base64;
import org.json.*; import java.io.*; import java.net.*; import java.util.*;
class Core {
  static String b64(String s){return new String(Base64.decode(s.trim().replace('-','+').replace('_','/'),Base64.DEFAULT));}
  static String http(String u,Proxy p)throws Exception{
    HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection(p);c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setRequestProperty("User-Agent","v2rayNG/1.8");
    try(InputStream in=c.getInputStream()){ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] b=new byte[8192];for(int n;(n=in.read(b))>0;){o.write(b,0,n);if(o.size()>5_000_000)throw new IOException("too big");}return o.toString("UTF-8");}
  }
  static List<String> links(String body){
    if(!body.contains("://"))body=b64(body);
    List<String> r=new ArrayList<>();for(String l:body.split("[\\r\\n]+"))if(l.trim().matches("(vless|vmess|trojan|ss)://.+"))r.add(l.trim());return r;
  }
  static String name(String l){try{if(l.startsWith("vmess"))return new JSONObject(b64(l.substring(8))).optString("ps","vmess");Uri u=Uri.parse(l);return u.getFragment()!=null?u.getFragment():String.valueOf(u.getHost());}catch(Exception e){return "config";}}
  static JSONObject parse(String l)throws Exception{
    JSONObject m=new JSONObject();
    if(l.startsWith("vmess://")){JSONObject v=new JSONObject(b64(l.substring(8)));
      return m.put("proto","vmess").put("host",v.getString("add")).put("port",v.getInt("port")).put("id",v.getString("id")).put("type",v.optString("net","tcp")).put("security",v.optString("tls")).put("sni",v.optString("sni",v.optString("host"))).put("wsHost",v.optString("host")).put("path",v.optString("path","/")).put("serviceName",v.optString("path")).put("fp",v.optString("fp")).put("alpn",v.optString("alpn")).put("headerType",v.optString("type"));}
    if(l.startsWith("ss://")){String s=l.substring(5).split("#")[0].split("\\?")[0].replaceAll("/$","");
      if(!s.contains("@"))s=b64(s);int at=s.lastIndexOf('@');String cred=Uri.decode(s.substring(0,at));if(!cred.contains(":"))cred=b64(cred);
      Uri u=Uri.parse("ss://x@"+s.substring(at+1));int c=cred.indexOf(':');
      return m.put("proto","shadowsocks").put("host",u.getHost()).put("port",u.getPort()).put("method",cred.substring(0,c)).put("id",cred.substring(c+1));}
    Uri u=Uri.parse(l);for(String k:u.getQueryParameterNames())m.put(k,u.getQueryParameter(k));
    if(u.getQueryParameter("host")!=null)m.put("wsHost",u.getQueryParameter("host"));
    if(!m.has("security")&&u.getScheme().equals("trojan"))m.put("security","tls");
    return m.put("proto",u.getScheme()).put("host",u.getHost()).put("port",u.getPort()).put("id",u.getUserInfo());
  }
  static JSONObject o(Object... kv)throws JSONException{JSONObject j=new JSONObject();for(int i=0;i<kv.length;i+=2)j.put((String)kv[i],kv[i+1]);return j;}
  static JSONArray a(Object... v){return new JSONArray(Arrays.asList(v));}
  static String config(String link)throws Exception{
    JSONObject m=parse(link);String p=m.getString("proto"),host=m.getString("host"),id=m.getString("id");int port=m.getInt("port");
    JSONObject set;
    if(p.equals("vless")||p.equals("vmess")){JSONObject user=o("id",id);if(p.equals("vless"))user.put("encryption",m.optString("encryption","none")).put("flow",m.optString("flow"));else user.put("security","auto");set=o("vnext",a(o("address",host,"port",port,"users",a(user))));}
    else set=o("servers",a(o("address",host,"port",port,"password",id,"method",m.optString("method"))));
    String net=m.optString("type","tcp"),sec=m.optString("security"),h=m.optString("wsHost"),sni=m.optString("sni",h),path=m.optString("path","/"),fp=m.optString("fp");
    if(sni.isEmpty())sni=host;if(fp.isEmpty())fp="chrome";
    JSONObject st=o("network",net);
    if(sec.equals("tls")){JSONObject t=o("serverName",sni,"fingerprint",fp);if(!m.optString("alpn").isEmpty())t.put("alpn",new JSONArray(Arrays.asList(m.getString("alpn").split(","))));st.put("security","tls").put("tlsSettings",t);}
    if(sec.equals("reality"))st.put("security","reality").put("realitySettings",o("serverName",sni,"fingerprint",fp,"publicKey",m.optString("pbk"),"shortId",m.optString("sid"),"spiderX",m.optString("spx")));
    if(net.equals("ws")||net.equals("httpupgrade")||net.equals("xhttp")){JSONObject t=o("path",path,"host",h);if(net.equals("xhttp"))t.put("mode",m.optString("mode","auto"));st.put(net+"Settings",t);}
    if(net.equals("grpc"))st.put("grpcSettings",o("serviceName",m.optString("serviceName")));
    if(net.equals("tcp")&&m.optString("headerType").equals("http"))st.put("tcpSettings",o("header",o("type","http","request",o("path",a(path),"headers",o("Host",a(h))))));
    return o("log",o("loglevel","warning"),
      "dns",o("servers",a("https://dns.adguard-dns.com/dns-query")),
      "inbounds",a(o("tag","in","listen","127.0.0.1","port",10808,"protocol","socks","settings",o("udp",true),"sniffing",o("enabled",true,"destOverride",a("http","tls","quic"))),o("listen","127.0.0.1","port",10809,"protocol","http")),
      "outbounds",a(o("tag","proxy","protocol",p,"settings",set,"streamSettings",st),o("tag","block","protocol","blackhole"),o("tag","dns-out","protocol","dns")),
      "routing",o("rules",a(o("type","field","inboundTag",a("in"),"port","53","outboundTag","dns-out"),o("type","field","domain",a("geosite:category-ads-all"),"outboundTag","block")))
    ).toString();
  }
  static int ping(String l){try{JSONObject m=parse(l);long t=System.nanoTime();try(Socket s=new Socket()){s.connect(new InetSocketAddress(m.getString("host"),m.getInt("port")),2500);}return (int)((System.nanoTime()-t)/1000000);}catch(Exception e){return 99999;}}
}
