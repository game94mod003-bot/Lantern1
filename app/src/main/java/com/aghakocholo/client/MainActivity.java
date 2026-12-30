package com.aghakocholo.client;
import android.app.*; import android.content.*; import android.graphics.*; import android.graphics.drawable.GradientDrawable; import android.net.VpnService;
import android.os.*; import android.view.*; import android.widget.*;
import org.json.JSONObject; import java.net.*; import java.util.*; import java.util.concurrent.*;
public class MainActivity extends Activity {
  SharedPreferences p; TextView info,traffic,cfg; Button connect; Flag flag; String before="…",pending,shown=""; final Handler ui=new Handler(Looper.getMainLooper());
  final ExecutorService io=Executors.newFixedThreadPool(4);
  @Override public void onCreate(Bundle s){
    super.onCreate(s);p=getSharedPreferences("a",0);
    FrameLayout root=new FrameLayout(this);root.setBackgroundColor(0xff0b1020);root.setFitsSystemWindows(true);
    flag=new Flag(this);root.addView(flag);
    LinearLayout v=col();v.setGravity(Gravity.CENTER_HORIZONTAL);v.setPadding(32,48,32,24);root.addView(v);
    text(v,"آقا کوچولو کلاینت",24);info=text(v,"",15);
    connect=new Button(this);connect.setTextSize(20);connect.setTextColor(-1);
    LinearLayout mid=col();mid.setGravity(Gravity.CENTER);mid.addView(connect,420,420);v.addView(mid,new LinearLayout.LayoutParams(-1,0,1));
    traffic=text(v,"",15);cfg=text(v,"",15);cfg.setOnClickListener(x->pick());
    button(v,"تونل است؟  (؟)",x->msg("تونل برای مواقع سخت فیلترینگ است و برای همهٔ اپراتورها کار می‌کند؛ اما کانفیگ غیرتونل برای بعضی اپراتورها کند و برای بعضی خوب وصل می‌شود.\n(تشخیص برنامه تخمینی است.)"));
    button(v,"➕ افزودن اشتراک",x->add());button(v,"پروکسی برنامه‌ها",x->apps());
    button(v,"محدودکنندهٔ اینترنت (روشن/خاموش)",x->start(Vpn.state.equals("block")?"off":"block"));
    setContentView(root);refreshCfg();lookup(false);
    connect.setOnClickListener(x->start(Vpn.state.equals("on")?"off":"on"));
  }
  LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
  TextView text(ViewGroup g,String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(-1);t.setGravity(Gravity.CENTER);t.setPadding(8,8,8,8);g.addView(t);return t;}
  void button(ViewGroup g,String s,View.OnClickListener c){Button b=new Button(this);b.setText(s);b.setOnClickListener(c);g.addView(b,-1,-2);}
  void msg(String s){if(!isFinishing())new AlertDialog.Builder(this).setMessage(s).setPositiveButton("باشه",null).show();}
  List<String> list(){String s=p.getString("links","");return s.isEmpty()?new ArrayList<>():new ArrayList<>(Arrays.asList(s.split("\n")));}
  void refreshCfg(){String l=p.getString("sel","");cfg.setText(l.isEmpty()?"کانفیگ: خودکار (سریع‌ترین) ▾":"کانفیگ: "+Core.name(l)+" ▾");}
  void add(){
    EditText e=new EditText(this);e.setHint("لینک اشتراک (https) یا کانفیگ");
    new AlertDialog.Builder(this).setView(e).setPositiveButton("افزودن",(d,w)->{String in=e.getText().toString().trim();io.execute(()->{try{
      List<String> n=Core.links(in.startsWith("http")?Core.http(in,Proxy.NO_PROXY):in);if(n.isEmpty())throw new Exception("کانفیگی پیدا نشد");
      ui.post(()->{LinkedHashSet<String> all=new LinkedHashSet<>(list());all.addAll(n);p.edit().putString("links",String.join("\n",all)).apply();msg(n.size()+" کانفیگ اضافه شد");});
    }catch(Exception x){ui.post(()->msg("خطا: "+x.getMessage()));}});}).show();
  }
  void pick(){
    List<String> l=list();List<String> names=new ArrayList<>();names.add("⚡ خودکار (سریع‌ترین)");for(String s:l)names.add(Core.name(s));
    new AlertDialog.Builder(this).setItems(names.toArray(new String[0]),(d,i)->{p.edit().putString("sel",i==0?"":l.get(i-1)).apply();refreshCfg();if(Vpn.state.equals("on"))start("on");})
      .setNeutralButton("حذف همه",(d,w)->{p.edit().remove("links").remove("sel").apply();refreshCfg();}).show();
  }
  void apps(){
    Intent q=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);TreeMap<String,String> m=new TreeMap<>();
    for(android.content.pm.ResolveInfo r:getPackageManager().queryIntentActivities(q,0))if(!r.activityInfo.packageName.equals(getPackageName()))m.put(r.loadLabel(getPackageManager())+"\n"+r.activityInfo.packageName,r.activityInfo.packageName);
    String[] names=m.keySet().toArray(new String[0]);Set<String> sel=new HashSet<>(p.getStringSet("apps",new HashSet<>()));boolean[] c=new boolean[names.length];for(int i=0;i<c.length;i++)c[i]=sel.contains(m.get(names[i]));
    new AlertDialog.Builder(this).setTitle("فقط این‌ها تونل شوند").setMultiChoiceItems(names,c,(d,i,on)->{if(on)sel.add(m.get(names[i]));else sel.remove(m.get(names[i]));})
      .setPositiveButton("روشن",(d,w)->save(true,sel)).setNegativeButton("خاموش",(d,w)->save(false,sel)).show();
  }
  void save(boolean on,Set<String> s){p.edit().putBoolean("perApp",on).putStringSet("apps",s).apply();if(Vpn.state.equals("on"))start("on");}
  void start(String mode){
    if(!mode.equals("off")){Intent i=VpnService.prepare(this);if(i!=null){pending=mode;startActivityForResult(i,1);return;}}
    String sel=p.getString("sel","");List<String> l=list();
    if(!mode.equals("on")||!sel.isEmpty()){send(mode,sel);return;}
    if(l.isEmpty()){add();return;}
    connect.setText("تست سرعت…");connect.setEnabled(false);
    io.execute(()->{ExecutorService e=Executors.newFixedThreadPool(16);List<Future<int[]>> f=new ArrayList<>();
      for(int i=0;i<l.size();i++){final int n=i;f.add(e.submit(()->new int[]{Core.ping(l.get(n)),n}));}
      int[] best={99999,-1};for(Future<int[]> x:f)try{int[] r=x.get();if(r[0]<best[0])best=r;}catch(Exception ignored){}
      e.shutdown();final int n=best[1];ui.post(()->{connect.setEnabled(true);if(n<0)msg("هیچ سروری پاسخ نداد");else send("on",l.get(n));});});
  }
  void send(String mode,String link){
    Intent i=new Intent(this,Vpn.class).putExtra("mode",mode).putExtra("link",link);
    if(mode.equals("off"))startService(i);else startForegroundService(i);
    ui.postDelayed(()->{boolean on=Vpn.state.equals("on");if(on)cfg.setText("متصل: "+Core.name(link)+" ▾");else refreshCfg();
      if(!Vpn.state.equals("block"))lookup(on);if(Vpn.state.startsWith("خطا"))msg(Vpn.state);},2000);
    if(mode.equals("on"))ui.postDelayed(()->tunnelCheck(link),6000);
  }
  @Override protected void onActivityResult(int r,int c,Intent d){if(r==1&&c==RESULT_OK)start(pending);}
  void lookup(boolean tunneled){
    io.execute(()->{try{
      JSONObject j=new JSONObject(Core.http("https://ipwho.is/",tunneled?new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",10809)):Proxy.NO_PROXY));
      String ip=j.getString("ip"),cc=j.getString("country_code");
      ui.post(()->{if(!tunneled)before=ip;shown="IP قبل تونل: "+before+(tunneled?"\nIP بعد تونل: "+ip:"");info.setText(shown);flag.set(cc);});
    }catch(Exception e){ui.post(()->info.setText("دریافت IP ناموفق بود"));}});
  }
  void tunnelCheck(String link){
    io.execute(()->{try{String ip=InetAddress.getByName(Core.parse(link).getString("host")).getHostAddress();
      String in=new JSONObject(Core.http("https://ipwho.is/"+ip,Proxy.NO_PROXY)).getString("country_code");
      ui.post(()->{if(Vpn.state.equals("on"))info.setText(shown+"\nتونل: "+(in.equals("IR")&&!flag.cc.equals("IR")?"بله (تخمینی)":"خیر (تخمینی)"));});
    }catch(Exception ignored){}});
  }
  final Runnable tick=new Runnable(){public void run(){
    String s=Vpn.state;if(connect.isEnabled())connect.setText(s.equals("on")?"قطع اتصال":"اتصال");
    GradientDrawable g=new GradientDrawable();g.setShape(GradientDrawable.OVAL);g.setColor(s.equals("on")?0xff16a34a:s.equals("block")?0xffdc2626:0xff4f46e5);g.setStroke(18,0x55ffffff);connect.setBackground(g);
    if(s.equals("on")){long[] t=TProxyService.TProxyGetStats();traffic.setText(String.format(Locale.US,"⬆ %.2f MB    ⬇ %.2f MB",t[1]/1048576.0,t[3]/1048576.0));}
    else traffic.setText(s.equals("block")?"⛔ اینترنت برنامه‌ها قطع است":"");
    ui.postDelayed(this,1000);}};
  @Override protected void onResume(){super.onResume();ui.post(tick);flag.run(true);}
  @Override protected void onPause(){ui.removeCallbacks(tick);flag.run(false);super.onPause();}
  static class Flag extends View {
    String cc="";Bitmap bmp;boolean live=true;final float[] mesh=new float[21*11*2];
    Flag(Context c){super(c);setAlpha(.35f);}
    void set(String code){if(code.length()!=2)return;cc=code;bmp=Bitmap.createBitmap(600,420,Bitmap.Config.ARGB_8888);Paint q=new Paint(1);q.setTextSize(450);q.setTextAlign(Paint.Align.CENTER);
      String e=new String(Character.toChars(0x1F1A5+code.charAt(0)))+new String(Character.toChars(0x1F1A5+code.charAt(1)));new Canvas(bmp).drawText(e,300,370,q);invalidate();}
    void run(boolean on){live=on;invalidate();}
    @Override protected void onDraw(Canvas c){
      if(bmp==null)return;float w=getWidth()*1.3f,h=w*.7f,t=SystemClock.uptimeMillis()/350f;int k=0;
      for(int y=0;y<=10;y++)for(int x=0;x<=20;x++){mesh[k++]=(getWidth()-w)/2+w*x/20;mesh[k++]=getHeight()*.2f+h*y/10+(float)Math.sin(x*.55f-t)*x*2.2f;}
      c.drawBitmapMesh(bmp,20,10,mesh,0,null,0,null);if(live)postInvalidateDelayed(33);}
  }
}
