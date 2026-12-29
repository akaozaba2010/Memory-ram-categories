package com.kazaba.memoryram;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public class MainActivity extends Activity {
    static class Phone { String name, brand, chipset, os; List<double[]> variants = new ArrayList<>(); boolean local; }
    static class Chip { String code, type, tech, dram, mfr, source; double storage; Double ram; Integer balls; boolean verified, local; }
    static class Item { int kind; String header; Phone phone; Chip chip; //0 header 1 phone 2 chip 3 empty
        static Item h(String s){Item i=new Item();i.kind=0;i.header=s;return i;}
        static Item p(Phone p){Item i=new Item();i.kind=1;i.phone=p;return i;}
        static Item c(Chip c){Item i=new Item();i.kind=2;i.chip=c;return i;}
        static Item e(String s){Item i=new Item();i.kind=3;i.header=s;return i;} }
    interface Sel { void onSel(Object v); }

    // palette
    static final int NAVY=0xFF0B2239, TEAL=0xFF0E7C86, TEAL_D=0xFF0A5E66, AMBER=0xFFF2A93B,
        BG=0xFFF2F5F7, CARD=0xFFFFFFFF, INK=0xFF16232E, MUTED=0xFF64748B, LINE=0xFFE2E8F0,
        TEAL_SOFT=0xFFE0F2F4, AMBER_SOFT=0xFFFEF3DC, RED_SOFT=0xFFFDECEC, RED=0xFFB3261E;

    List<Phone> phones = new ArrayList<>();
    List<Chip> chips = new ArrayList<>();
    Map<String,String> imageSlugs = new HashMap<>();
    List<Item> items = new ArrayList<>();
    CardAdapter adapter;
    LinearLayout controls, tabBar;
    TextView countBar;
    int tab = 0; //0 categories 1 chips 2 search 3 mine
    Double selStorage = 64.0, selRam = 4.0;
    String selBrand = null, chipType = null, chipMfr = null;
    Double chipStorage = null;
    String query = "";
    SharedPreferences prefs;
    ExecutorService imgExec = Executors.newFixedThreadPool(4);
    LruCache<String,Bitmap> imgCache = new LruCache<String,Bitmap>(8*1024*1024){
        protected int sizeOf(String k, Bitmap b){ return b.getByteCount(); } };

    int dp(int v){ return Math.round(v * getResources().getDisplayMetrics().density); }
    String fmt(double v){ if(v<1) return ((int)Math.round(v*1024))+"MB"; if(v==Math.floor(v)) return ((int)v)+""; return v+""; }
    String cat(double s,double r){ return fmt(s)+"+"+fmt(r); }
    String fmtGB(double v){ return v>=1024 ? fmt(v/1024)+"TB" : fmt(v)+"GB"; }
    boolean combined(Chip c){ return "eMCP".equals(c.type)||"uMCP".equals(c.type); }
    String norm(String t){ return t.toLowerCase(Locale.ROOT).replace("-","").replace(" ",""); }
    String chipSpec(Chip c){
        StringBuilder sb=new StringBuilder();
        sb.append(c.mfr.isEmpty()?"—":c.mfr).append(" • ").append(c.type).append(" • ").append(fmtGB(c.storage));
        if(c.ram!=null) sb.append(" + رام ").append(fmtGB(c.ram)).append(" (مدمج)");
        else if(combined(c)) sb.append(" (مدمج، الرام غير مسجل)");
        else sb.append(" (منفصل)");
        if(!c.tech.isEmpty()&&!c.tech.equals(c.type)) sb.append(" • ").append(c.tech);
        if(!c.dram.isEmpty()) sb.append(" • ").append(c.dram);
        if(c.balls!=null) sb.append(" • ").append(c.balls).append(" كرة");
        return sb.toString();
    }

    GradientDrawable round(int color,int radius){ GradientDrawable g=new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radius)); return g; }
    GradientDrawable roundStroke(int color,int radius,int stroke,int strokeColor){
        GradientDrawable g=round(color,radius); g.setStroke(dp(stroke),strokeColor); return g; }
    TextView tv(String s,float size,int color,boolean bold){
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if(bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return t;
    }
    TextView badge(String s,int bg,int fg){
        TextView t=tv(s,11,fg,true); t.setBackground(round(bg,20));
        t.setPadding(dp(8),dp(3),dp(8),dp(3));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(6)); lp.topMargin=dp(2); t.setLayoutParams(lp);
        return t;
    }

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("local",MODE_PRIVATE);
        loadData(); loadLocal();
        Collections.sort(phones,(a,c)->{int x=a.brand.compareToIgnoreCase(c.brand); return x!=0?x:a.name.compareToIgnoreCase(c.name);});
        sortChips();
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(header());
        controls=new LinearLayout(this); controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(dp(14),dp(10),dp(14),dp(4));
        ScrollView cscroll=new ScrollView(this); cscroll.addView(controls);
        root.addView(cscroll,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
        countBar=tv("",13,TEAL_D,true);
        countBar.setPadding(dp(16),dp(6),dp(16),dp(6));
        root.addView(countBar);
        ListView list=new ListView(this);
        list.setDivider(null); list.setDividerHeight(dp(8));
        list.setPadding(dp(14),dp(2),dp(14),dp(14)); list.setClipToPadding(false);
        list.setBackgroundColor(BG);
        adapter=new CardAdapter(); list.setAdapter(adapter);
        root.addView(list,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));
        list.setOnItemClickListener((p,v,pos,id)->{
            Item it=items.get(pos);
            if(it.kind==1) phoneDialog(it.phone);
            else if(it.kind==2) chipDialog(it.chip);
        });
        tabBar=new LinearLayout(this); tabBar.setBackgroundColor(CARD);
        tabBar.setElevation(dp(8)); tabBar.setPadding(dp(6),dp(4),dp(6),dp(6));
        root.addView(tabBar);
        setContentView(root);
        buildTabs(); buildControls(); refreshList();
    }

    View header(){
        LinearLayout h=new LinearLayout(this); h.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{NAVY,TEAL_D});
        h.setBackground(g); h.setPadding(dp(18),dp(18),dp(18),dp(14));
        LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
        TextView icon=tv("▦",30,AMBER,true); icon.setGravity(Gravity.CENTER);
        icon.setBackground(round(0x22FFFFFF,14));
        row.addView(icon,new LinearLayout.LayoutParams(dp(54),dp(54)));
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12),0,0,0);
        col.addView(tv("فئات الذاكرة والرام",22,Color.WHITE,true));
        col.addView(tv("مرجع الهواتف وشرائح الذاكرة للصيانة",13,0xFFC7D8E4,false));
        row.addView(col,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
        h.addView(row);
        LinearLayout pills=new LinearLayout(this); pills.setPadding(0,dp(12),0,0);
        pills.addView(headerPill(phones.size()+" جوال"));
        pills.addView(headerPill(chips.size()+" شريحة"));
        pills.addView(headerPill(categoryCount()+" فئة"));
        pills.addView(headerPill("صور عبر الإنترنت"));
        h.addView(pills);
        return h;
    }
    TextView headerPill(String s){
        TextView t=tv(s,12,Color.WHITE,true); t.setBackground(round(0x2AFFFFFF,20));
        t.setPadding(dp(10),dp(4),dp(10),dp(4));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(8)); t.setLayoutParams(lp); return t;
    }
    int categoryCount(){
        Set<String> s=new HashSet<>();
        for(Phone p:phones) for(double[] v:p.variants) s.add(v[0]+"/"+v[1]);
        return s.size();
    }

    void buildTabs(){
        tabBar.removeAllViews();
        String[][] tabs={{"▦","الفئات"},{"▤","الشرائح"},{"⌕","البحث"},{"★","إضافاتي"}};
        for(int i=0;i<4;i++){
            final int t=i;
            LinearLayout cell=new LinearLayout(this); cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER); cell.setPadding(dp(4),dp(6),dp(4),dp(6));
            boolean on=tab==t;
            cell.setBackground(on?round(TEAL_SOFT,14):round(Color.TRANSPARENT,14));
            TextView ic=tv(tabs[i][0],20,on?TEAL_D:MUTED,true); ic.setGravity(Gravity.CENTER);
            TextView lb=tv(tabs[i][1],13,on?TEAL_D:MUTED,on); lb.setGravity(Gravity.CENTER);
            cell.addView(ic); cell.addView(lb);
            cell.setOnClickListener(v->{ if(tab!=t){ tab=t; query=""; buildTabs(); buildControls(); refreshList(); }});
            tabBar.addView(cell,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
        }
    }

    EditText searchField(String hint){
        EditText et=new EditText(this);
        et.setHint(hint); et.setText(query); et.setSingleLine(true);
        et.setTextSize(15); et.setTextColor(INK); et.setHintTextColor(MUTED);
        et.setBackground(roundStroke(CARD,14,1,LINE));
        et.setPadding(dp(14),dp(10),dp(14),dp(10));
        et.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin=dp(8); et.setLayoutParams(lp);
        et.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){ query=e.toString(); refreshList(); }
            public void beforeTextChanged(CharSequence s,int a,int c,int d){}
            public void onTextChanged(CharSequence s,int a,int c,int d){}
        });
        return et;
    }

    View selectorRow(String label,List<String> labels,List<Object> values,Object selected,Sel sel){
        LinearLayout wrap=new LinearLayout(this); wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        wrap.setPadding(0,dp(3),0,dp(3));
        TextView lab=tv(label,13,MUTED,true);
        wrap.addView(lab,new LinearLayout.LayoutParams(dp(74),ViewGroup.LayoutParams.WRAP_CONTENT));
        HorizontalScrollView hs=new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row=new LinearLayout(this); row.setPadding(0,dp(2),0,dp(2));
        for(int i=0;i<labels.size();i++){
            final Object val=values.get(i);
            boolean on=selected==null?val==null:selected.equals(val);
            TextView chip=tv(labels.get(i),14,on?Color.WHITE:INK,on);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(on?round(TEAL,20):roundStroke(CARD,20,1,LINE));
            chip.setPadding(dp(13),dp(7),dp(13),dp(7));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(8)); chip.setLayoutParams(lp);
            chip.setOnClickListener(v->{ sel.onSel(val); buildControls(); refreshList(); });
            row.addView(chip);
        }
        hs.addView(row); wrap.addView(hs,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
        return wrap;
    }
    List<Double> distinctStorage(){ TreeSet<Double> s=new TreeSet<>(); for(Phone p:phones)for(double[] v:p.variants)s.add(v[0]); return new ArrayList<>(s); }
    List<Double> distinctRam(){ TreeSet<Double> s=new TreeSet<>(); for(Phone p:phones)for(double[] v:p.variants)s.add(v[1]); return new ArrayList<>(s); }

    Spinner styledSpinner(List<String> labels){
        Spinner sp=new Spinner(this);
        ArrayAdapter<String> ad=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,labels){
            public View getView(int pos,View cv,ViewGroup parent){
                TextView t=(TextView)super.getView(pos,cv,parent);
                t.setTextColor(INK); t.setTextSize(15); t.setPadding(dp(12),dp(10),dp(12),dp(10));
                t.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); return t;
            }
            public View getDropDownView(int pos,View cv,ViewGroup parent){
                TextView t=(TextView)super.getDropDownView(pos,cv,parent);
                t.setTextColor(INK); t.setTextSize(15); t.setPadding(dp(14),dp(12),dp(14),dp(12));
                t.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); return t;
            }
        };
        sp.setAdapter(ad);
        sp.setBackground(roundStroke(CARD,14,1,LINE));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin=dp(8); sp.setLayoutParams(lp);
        return sp;
    }

    void buildControls(){
        controls.removeAllViews();
        if(tab==0){
            // quick popular categories
            Map<String,Integer> counts=new HashMap<>(); Map<String,double[]> cats=new HashMap<>();
            for(Phone p:phones) for(double[] v:p.variants){
                String k=cat(v[0],v[1]); counts.put(k,counts.getOrDefault(k,0)+1); cats.put(k,v);
            }
            List<Map.Entry<String,Integer>> top=new ArrayList<>(counts.entrySet());
            Collections.sort(top,(a,c)->c.getValue()-a.getValue());
            List<String> labels=new ArrayList<>(); List<Object> vals=new ArrayList<>();
            for(int i=0;i<Math.min(10,top.size());i++){
                labels.add(top.get(i).getKey()+"  •  "+top.get(i).getValue());
                vals.add(top.get(i).getKey());
            }
            String cur=(selStorage!=null&&selRam!=null)?cat(selStorage,selRam):null;
            controls.addView(selectorRow("شائعة",labels,vals,cur,v->{
                double[] c=cats.get((String)v); selStorage=c[0]; selRam=c[1];
            }));
            List<String> sl=new ArrayList<>(); List<Object> sv=new ArrayList<>();
            sl.add("الكل"); sv.add(null);
            for(double d:distinctStorage()){ sl.add(fmtGB(d)); sv.add(d); }
            controls.addView(selectorRow("الذاكرة",sl,sv,selStorage,v->selStorage=(Double)v));
            List<String> rl=new ArrayList<>(); List<Object> rv=new ArrayList<>();
            rl.add("الكل"); rv.add(null);
            for(double d:distinctRam()){ rl.add(fmtGB(d)); rv.add(d); }
            controls.addView(selectorRow("الرام",rl,rv,selRam,v->selRam=(Double)v));
            // brand spinner with counts
            Map<String,Integer> bc=new TreeMap<>();
            for(Phone p:phones) bc.put(p.brand,bc.getOrDefault(p.brand,0)+1);
            List<String> bl=new ArrayList<>(); final List<String> bv=new ArrayList<>();
            bl.add("الشركة: الكل"); bv.add(null);
            for(Map.Entry<String,Integer> e:bc.entrySet()){ bl.add(e.getKey()+" ("+e.getValue()+")"); bv.add(e.getKey()); }
            Spinner sp=styledSpinner(bl);
            int idx=bv.indexOf(selBrand); if(idx>=0) sp.setSelection(idx);
            sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
                public void onItemSelected(AdapterView<?> p,View v,int i,long id){
                    String nb=bv.get(i);
                    if(nb==null?selBrand!=null:!nb.equals(selBrand)){ selBrand=nb; refreshList(); }
                }
                public void onNothingSelected(AdapterView<?> p){}
            });
            LinearLayout bsRow=new LinearLayout(this);
            LinearLayout.LayoutParams splp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);
            splp.setMarginEnd(dp(8)); sp.setLayoutParams(splp);
            bsRow.addView(sp);
            EditText sf=searchField("ابحث باسم الجوال…");
            sf.setLayoutParams(new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
            bsRow.addView(sf);
            controls.addView(bsRow);
        } else if(tab==1){
            controls.addView(searchField("ابحث برقم الشريحة أو الشركة: KMDX60018M أو JZ103 أو Micron…"));
            Map<String,Integer> tc=new LinkedHashMap<>();
            for(String t:new String[]{"eMCP","uMCP","eMMC","UFS"}) tc.put(t,0);
            for(Chip c:chips) if(tc.containsKey(c.type)) tc.put(c.type,tc.get(c.type)+1);
            List<String> tl=new ArrayList<>(); List<Object> tvv=new ArrayList<>();
            tl.add("الكل ("+chips.size()+")"); tvv.add(null);
            for(Map.Entry<String,Integer> e:tc.entrySet()){ tl.add(e.getKey()+" ("+e.getValue()+")"); tvv.add(e.getKey()); }
            controls.addView(selectorRow("النوع",tl,tvv,chipType,v->chipType=(String)v));
            TreeSet<Double> cs=new TreeSet<>(); for(Chip c:chips) if(c.storage>0) cs.add(c.storage);
            List<String> sl=new ArrayList<>(); List<Object> sv=new ArrayList<>();
            sl.add("الكل"); sv.add(null);
            for(double d:cs){ sl.add(fmtGB(d)); sv.add(d); }
            controls.addView(selectorRow("السعة",sl,sv,chipStorage,v->chipStorage=(Double)v));
            Map<String,Integer> mc=new TreeMap<>();
            for(Chip c:chips) mc.put(c.mfr.isEmpty()?"—":c.mfr,mc.getOrDefault(c.mfr.isEmpty()?"—":c.mfr,0)+1);
            List<Map.Entry<String,Integer>> ms=new ArrayList<>(mc.entrySet());
            Collections.sort(ms,(a,c)->c.getValue()-a.getValue());
            List<String> ml=new ArrayList<>(); final List<String> mv=new ArrayList<>();
            ml.add("شركة الشريحة: الكل"); mv.add(null);
            for(Map.Entry<String,Integer> e:ms){ ml.add(e.getKey()+" ("+e.getValue()+")"); mv.add(e.getKey()); }
            Spinner sp=styledSpinner(ml);
            int idx=mv.indexOf(chipMfr); if(idx>=0) sp.setSelection(idx);
            sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
                public void onItemSelected(AdapterView<?> p,View v,int i,long id){
                    String nb=mv.get(i);
                    if(nb==null?chipMfr!=null:!nb.equals(chipMfr)){ chipMfr=nb; refreshList(); }
                }
                public void onNothingSelected(AdapterView<?> p){}
            });
            controls.addView(sp);
        } else if(tab==2){
            controls.addView(searchField("ابحث عن جوال أو شريحة أو شركة…"));
            List<String> ex=Arrays.asList("KMDX60018M","JZ103","Micron","Samsung","Galaxy A15","eMCP");
            List<Object> ev=new ArrayList<>(ex);
            controls.addView(selectorRow("أمثلة",ex,ev,query.isEmpty()?null:query,v->query=(String)v));
        } else {
            LinearLayout row=new LinearLayout(this);
            Button ap=bigButton("＋ إضافة جوال",TEAL,Color.WHITE);
            ap.setOnClickListener(v->addPhoneDialog());
            Button ac=bigButton("＋ إضافة شريحة",NAVY,Color.WHITE);
            ac.setOnClickListener(v->addChipDialog());
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);
            lp.setMarginEnd(dp(8)); row.addView(ap,lp);
            row.addView(ac,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
            controls.addView(row);
            TextView note=tv("إضافاتك وتسجيلاتك محفوظة على جهازك فقط. اضغط أي عنصر لعرضه، واحذفه من داخل نافذته.",13,MUTED,false);
            note.setPadding(0,dp(10),0,dp(4)); controls.addView(note);
        }
    }
    Button bigButton(String s,int bg,int fg){
        Button b=new Button(this); b.setText(s); b.setTextSize(15); b.setTextColor(fg);
        b.setTypeface(Typeface.DEFAULT_BOLD); b.setBackground(round(bg,14));
        b.setPadding(dp(10),dp(12),dp(10),dp(12)); b.setAllCaps(false);
        return b;
    }

    void sortChips(){
        Collections.sort(chips,(a,c)->{
            int x=a.mfr.compareToIgnoreCase(c.mfr); if(x!=0)return x;
            x=typeOrder(a.type)-typeOrder(c.type); if(x!=0)return x;
            x=Double.compare(a.storage,c.storage); if(x!=0)return x;
            double ar=a.ram==null?-1:a.ram, cr=c.ram==null?-1:c.ram;
            x=Double.compare(ar,cr); if(x!=0)return x;
            return a.code.compareToIgnoreCase(c.code);
        });
    }
    int typeOrder(String t){ return "eMCP".equals(t)?0:"uMCP".equals(t)?1:"eMMC".equals(t)?2:"UFS".equals(t)?3:4; }

    void refreshList(){
        if(adapter==null) return;
        items.clear();
        String q=query.trim().toLowerCase(Locale.ROOT);
        if(tab==0){
            List<Phone> res=new ArrayList<>();
            for(Phone p:phones){
                if(selBrand!=null&&!p.brand.equals(selBrand)) continue;
                if(!q.isEmpty()&&!p.name.toLowerCase(Locale.ROOT).contains(q)) continue;
                boolean m=false;
                for(double[] v:p.variants)
                    if((selStorage==null||v[0]==selStorage)&&(selRam==null||v[1]==selRam)){ m=true; break; }
                if(m) res.add(p);
            }
            String curBrand=null; int n=0;
            for(Phone p:res){
                if(!p.brand.equals(curBrand)){
                    curBrand=p.brand; n=0;
                    for(Phone x:res) if(x.brand.equals(curBrand)) n++;
                    items.add(Item.h(curBrand+"  •  "+n));
                }
                items.add(Item.p(p));
            }
            if(res.isEmpty()) items.add(Item.e("لا جوالات مطابقة لهذا الاختيار."));
            countBar.setText("الجوالات: "+res.size()
                +(selStorage!=null&&selRam!=null?"   •   فئة "+cat(selStorage,selRam):"")
                +(selBrand!=null?"   •   "+selBrand:""));
        } else if(tab==1){
            String nq=norm(q);
            List<Chip> res=new ArrayList<>();
            for(Chip c:chips){
                if(chipType!=null&&!chipType.equals(c.type)) continue;
                if(chipStorage!=null&&c.storage!=chipStorage) continue;
                String mfr=c.mfr.isEmpty()?"—":c.mfr;
                if(chipMfr!=null&&!chipMfr.equals(mfr)) continue;
                if(!nq.isEmpty()&&!norm(c.code+" "+c.mfr+" "+c.type+" "+c.tech).contains(nq)) continue;
                res.add(c);
            }
            String cur=null;
            for(Chip c:res){
                String mfr=c.mfr.isEmpty()?"—":c.mfr;
                if(!mfr.equals(cur)){
                    cur=mfr; int n=0; for(Chip x:res) if((x.mfr.isEmpty()?"—":x.mfr).equals(cur)) n++;
                    items.add(Item.h(cur+"  •  "+n+" شريحة"));
                }
                items.add(Item.c(c));
            }
            if(res.isEmpty()) items.add(Item.e("لا شرائح مطابقة."));
            countBar.setText("الشرائح: "+res.size()+(chipType!=null?"   •   "+chipType:"")
                +(chipStorage!=null?"   •   "+fmtGB(chipStorage):"")+(chipMfr!=null?"   •   "+chipMfr:""));
        } else if(tab==2){
            if(q.isEmpty()){
                items.add(Item.e("اكتب اسم جوال مثل Galaxy A15، أو رقم شريحة مثل KMDX60018M أو JZ103، أو شركة مثل Micron."));
                countBar.setText("بحث موحّد في الجوالات والشرائح");
            } else {
                String nq=norm(q);
                List<Phone> rp=new ArrayList<>(); List<Chip> rc=new ArrayList<>();
                for(Phone p:phones)
                    if(p.name.toLowerCase(Locale.ROOT).contains(q)||p.brand.toLowerCase(Locale.ROOT).contains(q)
                        ||p.chipset.toLowerCase(Locale.ROOT).contains(q)) rp.add(p);
                for(Chip c:chips)
                    if(norm(c.code+" "+c.mfr+" "+c.type+" "+c.tech).contains(nq)) rc.add(c);
                if(!rp.isEmpty()){ items.add(Item.h("الجوالات  •  "+rp.size())); for(Phone p:rp) items.add(Item.p(p)); }
                if(!rc.isEmpty()){ items.add(Item.h("الشرائح  •  "+rc.size())); for(Chip c:rc) items.add(Item.c(c)); }
                if(rp.isEmpty()&&rc.isEmpty()) items.add(Item.e("لا نتائج لـ «"+query.trim()+"»."));
                countBar.setText("النتائج: "+rp.size()+" جوال  •  "+rc.size()+" شريحة");
            }
        } else {
            List<Phone> lp=new ArrayList<>(); List<Chip> lc=new ArrayList<>();
            for(Phone p:phones) if(p.local) lp.add(p);
            for(Chip c:chips) if(c.local) lc.add(c);
            List<String> recorded=new ArrayList<>();
            for(String k:prefs.getAll().keySet()) if(k.startsWith("chip_")) recorded.add(k.substring(5));
            Collections.sort(recorded);
            if(!lp.isEmpty()){ items.add(Item.h("جوالات أضفتها  •  "+lp.size())); for(Phone p:lp) items.add(Item.p(p)); }
            if(!lc.isEmpty()){ items.add(Item.h("شرائح أضفتها  •  "+lc.size())); for(Chip c:lc) items.add(Item.c(c)); }
            if(!recorded.isEmpty()){
                items.add(Item.h("شرائح سجّلتها على بوردات  •  "+recorded.size()));
                for(String name:recorded){
                    Phone found=null;
                    for(Phone p:phones) if(p.name.equals(name)){ found=p; break; }
                    if(found!=null) items.add(Item.p(found));
                    else items.add(Item.e(name+" — "+prefs.getString("chip_"+name,"")));
                }
            }
            if(lp.isEmpty()&&lc.isEmpty()&&recorded.isEmpty())
                items.add(Item.e("لا إضافات بعد. أضف جوالاً أو شريحة، أو سجّل رقم شريحة وجدتها على بورد من نافذة أي جوال."));
            countBar.setText("إضافاتي: "+lp.size()+" جوال  •  "+lc.size()+" شريحة  •  "+recorded.size()+" تسجيل بورد");
        }
        adapter.notifyDataSetChanged();
    }

    // ---------- cards ----------
    class Holder {
        LinearLayout root, outer, badges; FrameLayout imgFrame; ImageView img;
        TextView initial, title, sub;
    }
    class CardAdapter extends BaseAdapter {
        public int getCount(){ return items.size(); }
        public Object getItem(int i){ return items.get(i); }
        public long getItemId(int i){ return i; }
        public int getViewTypeCount(){ return 2; }
        public int getItemViewType(int i){ return items.get(i).kind==1||items.get(i).kind==2?1:0; }
        public boolean isEnabled(int i){ int k=items.get(i).kind; return k==1||k==2; }
        public View getView(int pos,View cv,ViewGroup parent){
            Item it=items.get(pos);
            if(it.kind==0||it.kind==3){
                TextView t;
                if(cv instanceof TextView) t=(TextView)cv; else t=new TextView(MainActivity.this);
                t.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                if(it.kind==0){
                    t.setText(it.header); t.setTextSize(15); t.setTextColor(NAVY);
                    t.setTypeface(Typeface.DEFAULT_BOLD);
                    t.setPadding(dp(4),dp(14),dp(4),dp(2));
                    t.setBackgroundColor(Color.TRANSPARENT);
                } else {
                    t.setText(it.header); t.setTextSize(14); t.setTextColor(MUTED);
                    t.setTypeface(Typeface.DEFAULT);
                    t.setBackground(roundStroke(CARD,14,1,LINE));
                    t.setPadding(dp(16),dp(16),dp(16),dp(16));
                }
                return t;
            }
            Holder h;
            if(cv!=null&&cv.getTag() instanceof Holder){ h=(Holder)cv.getTag(); }
            else {
                h=new Holder();
                LinearLayout outer=new LinearLayout(MainActivity.this);
                outer.setOrientation(LinearLayout.VERTICAL);
                outer.setPadding(0,0,0,dp(8));
                h.root=new LinearLayout(MainActivity.this);
                h.root.setOrientation(LinearLayout.HORIZONTAL);
                h.root.setGravity(Gravity.CENTER_VERTICAL);
                h.root.setBackground(roundStroke(CARD,18,1,LINE));
                h.root.setElevation(dp(2));
                h.root.setPadding(dp(12),dp(10),dp(12),dp(10));
                h.root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                h.imgFrame=new FrameLayout(MainActivity.this);
                h.imgFrame.setBackground(round(TEAL_SOFT,14));
                h.initial=tv("",22,TEAL_D,true); h.initial.setGravity(Gravity.CENTER);
                h.imgFrame.addView(h.initial,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
                h.img=new ImageView(MainActivity.this);
                h.img.setScaleType(ImageView.ScaleType.FIT_CENTER);
                h.imgFrame.addView(h.img,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
                LinearLayout.LayoutParams ilp=new LinearLayout.LayoutParams(dp(62),dp(78));
                ilp.setMarginEnd(dp(12)); h.root.addView(h.imgFrame,ilp);
                LinearLayout col=new LinearLayout(MainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                h.title=tv("",16,INK,true);
                h.sub=tv("",13,MUTED,false);
                h.badges=new LinearLayout(MainActivity.this);
                h.badges.setPadding(0,dp(4),0,0);
                col.addView(h.title); col.addView(h.sub); col.addView(h.badges);
                h.root.addView(col,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
                TextView arrow=tv("‹",22,MUTED,false); arrow.setGravity(Gravity.CENTER);
                h.root.addView(arrow,new LinearLayout.LayoutParams(dp(24),ViewGroup.LayoutParams.WRAP_CONTENT));
                outer.addView(h.root);
                outer.setTag(h);
                h.outer=outer;
            }
            h.badges.removeAllViews();
            if(it.kind==1){
                Phone p=it.phone;
                h.title.setText(p.name);
                h.title.setTextDirection(View.TEXT_DIRECTION_LTR);
                h.title.setGravity(Gravity.START);
                StringBuilder sb=new StringBuilder(p.brand);
                if(!p.chipset.isEmpty()) sb.append("  •  ").append(p.chipset);
                h.sub.setText(sb.toString());
                // variant badges, highlight selected category
                int shownB=0;
                for(double[] v:p.variants){
                    if(shownB>=5){ h.badges.addView(badge("+"+(p.variants.size()-5),BG,MUTED)); break; }
                    boolean cur=selStorage!=null&&selRam!=null&&v[0]==selStorage&&v[1]==selRam&&tab==0;
                    h.badges.addView(badge(cat(v[0],v[1]),cur?AMBER_SOFT:TEAL_SOFT,cur?0xFF8A5A00:TEAL_D));
                    shownB++;
                }
                String rec=prefs.getString("chip_"+p.name,"");
                if(!rec.isEmpty()) h.badges.addView(badge("شريحة مسجلة: "+rec,AMBER_SOFT,0xFF8A5A00));
                h.initial.setText(p.brand.isEmpty()?"؟":p.brand.substring(0,1).toUpperCase(Locale.ROOT));
                h.img.setImageBitmap(null);
                String slug=imageSlugs.get(p.name);
                h.img.setTag(slug);
                if(slug!=null) loadImage(slug,h.img);
            } else {
                Chip c=it.chip;
                h.title.setText(c.code);
                h.title.setTextDirection(View.TEXT_DIRECTION_LTR);
                h.title.setGravity(Gravity.START);
                h.title.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
                h.sub.setText(chipSpec(c));
                h.badges.addView(badge(c.type,TEAL_SOFT,TEAL_D));
                h.badges.addView(badge(fmtGB(c.storage)+(c.ram!=null?" + "+fmtGB(c.ram):""),AMBER_SOFT,0xFF8A5A00));
                h.badges.addView(badge(combined(c)?"مدمج":"منفصل",BG,MUTED));
                if(c.balls!=null) h.badges.addView(badge(c.balls+" كرة",BG,MUTED));
                if(c.local) h.badges.addView(badge("إضافتي",AMBER_SOFT,0xFF8A5A00));
                h.initial.setText("▤");
                h.img.setTag(null); h.img.setImageBitmap(null);
            }
            if(it.kind==1) h.title.setTypeface(Typeface.DEFAULT_BOLD);
            return h.outer;
        }
    }

    // ---------- phone images (online, cached; app works offline without them) ----------
    void loadImage(final String slug,final ImageView iv){
        Bitmap cached=imgCache.get(slug);
        if(cached!=null){ iv.setImageBitmap(cached); return; }
        imgExec.execute(()->{
            Bitmap bmp=null;
            try{
                File dir=new File(getCacheDir(),"phone_images");
                if(!dir.exists()) dir.mkdirs();
                File f=new File(dir,slug+".jpg");
                if(f.exists()&&f.length()>0) bmp=decodeSampled(f);
                if(bmp==null){
                    HttpURLConnection con=(HttpURLConnection)new URL(
                        "https://fdn2.gsmarena.com/vv/bigpic/"+slug+".jpg").openConnection();
                    con.setConnectTimeout(8000); con.setReadTimeout(10000);
                    con.setRequestProperty("User-Agent","Mozilla/5.0 (Android) MemoryRamApp/1.2");
                    if(con.getResponseCode()==200){
                        InputStream in=con.getInputStream();
                        FileOutputStream out=new FileOutputStream(f);
                        byte[] buf=new byte[16384]; int n;
                        while((n=in.read(buf))>0) out.write(buf,0,n);
                        out.close(); in.close();
                        bmp=decodeSampled(f);
                    }
                    con.disconnect();
                }
            }catch(Exception ignored){}
            if(bmp!=null){
                imgCache.put(slug,bmp);
                final Bitmap fb=bmp;
                runOnUiThread(()->{ if(slug.equals(iv.getTag())) iv.setImageBitmap(fb); });
            }
        });
    }
    Bitmap decodeSampled(File f){
        BitmapFactory.Options o=new BitmapFactory.Options(); o.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(f.getAbsolutePath(),o);
        int sample=1;
        while(o.outWidth/(sample*2)>=160&&o.outHeight/(sample*2)>=160) sample*=2;
        BitmapFactory.Options o2=new BitmapFactory.Options(); o2.inSampleSize=sample;
        return BitmapFactory.decodeFile(f.getAbsolutePath(),o2);
    }

    List<Chip> matchingChips(double s,double r){
        List<Chip> out=new ArrayList<>();
        for(Chip c:chips)
            if(c.storage==s&&(c.ram!=null?c.ram==r:!combined(c))) out.add(c);
        return out;
    }

    void phoneDialog(Phone p){
        LinearLayout ll=new LinearLayout(this); ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(dp(20),dp(8),dp(20),dp(8));
        ll.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        String slug=imageSlugs.get(p.name);
        if(slug!=null){
            FrameLayout fr=new FrameLayout(this);
            fr.setBackground(round(TEAL_SOFT,16));
            TextView ini=tv(p.brand.isEmpty()?"؟":p.brand.substring(0,1).toUpperCase(Locale.ROOT),34,TEAL_D,true);
            ini.setGravity(Gravity.CENTER);
            fr.addView(ini,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
            ImageView iv=new ImageView(this); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setTag(slug);
            fr.addView(iv,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout.LayoutParams flp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(210));
            flp.bottomMargin=dp(12); ll.addView(fr,flp);
            loadImage(slug,iv);
        }
        StringBuilder sb=new StringBuilder();
        sb.append("الشركة: ").append(p.brand).append("\n");
        if(!p.chipset.isEmpty()) sb.append("المعالج: ").append(p.chipset).append("\n");
        if(!p.os.isEmpty()) sb.append("النظام: ").append(p.os).append("\n");
        sb.append("\nالفئات (ذاكرة+رام):\n");
        for(double[] v:p.variants) sb.append("• ").append(cat(v[0],v[1])).append("\n");
        String recorded=prefs.getString("chip_"+p.name,"");
        sb.append("\nشريحة الذاكرة الداخلية:\n");
        if(!recorded.isEmpty()) sb.append("مسجلة عندك من البورد: ").append(recorded).append("\n");
        else sb.append("غير مؤكدة — لا يوجد ربط موثق برقم شريحة المصنع لهذا الموديل.\n");
        // matching chips grouped combined / standalone
        TreeSet<String> seen=new TreeSet<>();
        StringBuilder comb=new StringBuilder(), stand=new StringBuilder();
        int nc=0,ns=0;
        for(double[] v:p.variants)
            for(Chip c:matchingChips(v[0],v[1]))
                if(seen.add(c.code)){
                    if(combined(c)){ comb.append("• ").append(c.code).append(" — ").append(chipSpec(c)).append("\n"); nc++; }
                    else { stand.append("• ").append(c.code).append(" — ").append(chipSpec(c)).append("\n"); ns++; }
                }
        if(nc>0) sb.append("\nشرائح مدمجة مطابقة للفئة (").append(nc).append(") — غير مؤكدة لهذا الجهاز بعينه:\n").append(comb);
        if(ns>0) sb.append("\nشرائح منفصلة بسعة الذاكرة (").append(ns).append(") — غير مؤكدة لهذا الجهاز بعينه:\n").append(stand);
        if(nc==0&&ns==0) sb.append("\nلا شرائح مطابقة مسجلة لهذه الفئة.\n");
        TextView body=tv(sb.toString(),14,INK,false);
        body.setTextIsSelectable(true); body.setLineSpacing(dp(3),1f);
        ll.addView(body);
        ScrollView sv=new ScrollView(this); sv.addView(ll);
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(p.name).setView(sv)
            .setPositiveButton("إغلاق",null)
            .setNeutralButton("تسجيل شريحة وجدتها",(d,w)->recordChipDialog(p));
        if(p.local) b.setNegativeButton("حذف إضافتي",(d,w)->{ deleteLocalPhone(p); refreshList(); });
        b.show();
    }

    void recordChipDialog(Phone p){
        EditText et=new EditText(this);
        et.setHint("رقم الشريحة كما وجدته على البورد");
        et.setText(prefs.getString("chip_"+p.name,""));
        et.setPadding(dp(20),dp(14),dp(20),dp(14));
        new AlertDialog.Builder(this).setTitle("شريحة "+p.name).setView(et)
            .setPositiveButton("حفظ",(d,w)->{
                String v=et.getText().toString().trim();
                if(v.isEmpty()) prefs.edit().remove("chip_"+p.name).apply();
                else prefs.edit().putString("chip_"+p.name,v).apply();
                Toast.makeText(this,"تم الحفظ",Toast.LENGTH_SHORT).show();
                refreshList();
            }).setNegativeButton("إلغاء",null).show();
    }

    void chipDialog(Chip c){
        StringBuilder sb=new StringBuilder();
        sb.append(chipSpec(c)).append("\n");
        if(c.code.startsWith("JZ"))
            sb.append("JZ هو كود FBGA المطبوع على شريحة Micron نفسها، وليس شركة مستقلة.\n");
        String src="mic-jz".equals(c.source)?"مرجع أكواد MIC Solutions (كود مطبوع Micron)"
            :"user-table".equals(c.source)?"جدولك المعتمد"
            :"catalog".equals(c.source)?"كتالوج شرائح":c.source;
        sb.append("المصدر: ").append(src).append(c.verified?" (موثقة)":"").append("\n");
        String base=c.code.contains("-")?c.code.substring(0,c.code.indexOf('-')):c.code;
        StringBuilder vars=new StringBuilder();
        for(Chip o:chips)
            if(o!=c&&o.code.startsWith(base+"-")) vars.append("• ").append(o.code).append("\n");
        if(vars.length()>0)
            sb.append("\nإصدارات قريبة تختلف باللاحقة بعد الشرطة (ليست مكررة؛ اللاحقة قد تعني درجة/حرارة/مراجعة):\n").append(vars);
        if(c.ram!=null){
            int n=0;
            for(Phone p:phones) for(double[] v:p.variants)
                if(v[0]==c.storage&&v[1]==c.ram){ n++; break; }
            sb.append("\nجوالات فئتها ").append(cat(c.storage,c.ram)).append(": ").append(n)
              .append("\n(مطابقة فئة، ليست تأكيداً أنها داخل جهاز بعينه — غير مؤكدة)");
        }
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(c.code).setMessage(sb.toString())
            .setPositiveButton("إغلاق",null)
            .setNeutralButton("نسخ الكود",(d,w)->{
                ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("chip",c.code));
                Toast.makeText(this,"نُسخ "+c.code,Toast.LENGTH_SHORT).show();
            });
        if(c.ram!=null) b.setNegativeButton("جوالات الفئة",(d,w)->{
            tab=0; selStorage=c.storage; selRam=c.ram; query="";
            buildTabs(); buildControls(); refreshList();
        });
        else if(c.local) b.setNegativeButton("حذف إضافتي",(d,w)->{ deleteLocalChip(c); refreshList(); });
        b.show();
    }

    EditText field(LinearLayout ll,String hint){
        EditText et=new EditText(this); et.setHint(hint);
        et.setBackground(roundStroke(BG,12,1,LINE));
        et.setPadding(dp(14),dp(10),dp(14),dp(10));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin=dp(8); et.setLayoutParams(lp);
        ll.addView(et); return et;
    }
    LinearLayout dialogLayout(){
        LinearLayout ll=new LinearLayout(this); ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(dp(20),dp(4),dp(20),dp(8));
        ll.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return ll;
    }
    void addPhoneDialog(){
        LinearLayout ll=dialogLayout();
        EditText name=field(ll,"اسم الجوال"), brand=field(ll,"الشركة (اختياري)"),
                 st=field(ll,"الذاكرة GB مثل 64"), rm=field(ll,"الرام GB مثل 4");
        new AlertDialog.Builder(this).setTitle("إضافة جوال").setView(ll)
            .setPositiveButton("حفظ",(d,w)->{
                try{
                    Phone p=new Phone();
                    p.name=name.getText().toString().trim();
                    if(p.name.isEmpty()) throw new Exception();
                    String br=brand.getText().toString().trim();
                    p.brand=br.isEmpty()?p.name.split(" ")[0]:br;
                    p.chipset=""; p.os=""; p.local=true;
                    double s=Double.parseDouble(st.getText().toString()), r=Double.parseDouble(rm.getText().toString());
                    p.variants.add(new double[]{s,r});
                    phones.add(0,p); saveLocalPhone(p);
                    tab=3; buildTabs(); buildControls(); refreshList();
                }catch(Exception e){ Toast.makeText(this,"أدخل اسماً وأرقاماً صحيحة",Toast.LENGTH_SHORT).show(); }
            }).setNegativeButton("إلغاء",null).show();
    }
    void addChipDialog(){
        LinearLayout ll=dialogLayout();
        EditText code=field(ll,"رقم الشريحة"), mfr=field(ll,"الشركة مثل Micron"),
                 type=field(ll,"النوع eMCP/uMCP/eMMC/UFS"),
                 st=field(ll,"الذاكرة GB"), rm=field(ll,"الرام GB (اتركه فارغاً للمنفصل)"),
                 balls=field(ll,"الكرات (اختياري)");
        new AlertDialog.Builder(this).setTitle("إضافة شريحة").setView(ll)
            .setPositiveButton("حفظ",(d,w)->{
                try{
                    Chip c=new Chip();
                    c.code=code.getText().toString().trim();
                    if(c.code.isEmpty()) throw new Exception();
                    c.mfr=mfr.getText().toString().trim();
                    c.type=type.getText().toString().trim();
                    c.storage=Double.parseDouble(st.getText().toString());
                    String r=rm.getText().toString().trim();
                    c.ram=r.isEmpty()?null:Double.parseDouble(r);
                    String bl=balls.getText().toString().trim();
                    c.balls=bl.isEmpty()?null:Integer.parseInt(bl);
                    c.tech=""; c.dram=""; c.source="إضافة محلية"; c.verified=false; c.local=true;
                    chips.add(0,c); sortChips(); saveLocalChip(c);
                    tab=3; buildTabs(); buildControls(); refreshList();
                }catch(Exception e){ Toast.makeText(this,"أدخل بيانات صحيحة",Toast.LENGTH_SHORT).show(); }
            }).setNegativeButton("إلغاء",null).show();
    }
    void saveLocalPhone(Phone p){
        try{
            JSONArray a=new JSONArray(prefs.getString("phones","[]"));
            JSONArray v=new JSONArray(); v.put(p.variants.get(0)[0]); v.put(p.variants.get(0)[1]);
            JSONArray vs=new JSONArray(); vs.put(v);
            a.put(new JSONArray().put(p.name).put(p.brand).put("").put("").put(vs));
            prefs.edit().putString("phones",a.toString()).apply();
        }catch(Exception ignored){}
    }
    void saveLocalChip(Chip c){
        try{
            JSONArray a=new JSONArray(prefs.getString("chips","[]"));
            JSONObject o=new JSONObject();
            o.put("code",c.code); o.put("type",c.type); o.put("storage",c.storage);
            o.put("ram",c.ram==null?JSONObject.NULL:c.ram);
            o.put("balls",c.balls==null?JSONObject.NULL:c.balls);
            o.put("tech",""); o.put("dram",""); o.put("mfr",c.mfr);
            o.put("source","إضافة محلية"); o.put("verified",false);
            a.put(o); prefs.edit().putString("chips",a.toString()).apply();
        }catch(Exception ignored){}
    }
    void deleteLocalPhone(Phone p){
        phones.remove(p);
        try{
            JSONArray a=new JSONArray(prefs.getString("phones","[]")); JSONArray out=new JSONArray();
            for(int i=0;i<a.length();i++) if(!a.getJSONArray(i).getString(0).equals(p.name)) out.put(a.getJSONArray(i));
            prefs.edit().putString("phones",out.toString()).apply();
        }catch(Exception ignored){}
        Toast.makeText(this,"حُذف "+p.name,Toast.LENGTH_SHORT).show();
    }
    void deleteLocalChip(Chip c){
        chips.remove(c);
        try{
            JSONArray a=new JSONArray(prefs.getString("chips","[]")); JSONArray out=new JSONArray();
            for(int i=0;i<a.length();i++) if(!a.getJSONObject(i).getString("code").equals(c.code)) out.put(a.getJSONObject(i));
            prefs.edit().putString("chips",out.toString()).apply();
        }catch(Exception ignored){}
        Toast.makeText(this,"حُذفت "+c.code,Toast.LENGTH_SHORT).show();
    }
    void loadLocal(){
        try{
            JSONArray a=new JSONArray(prefs.getString("phones","[]"));
            for(int i=0;i<a.length();i++){ Phone p=parsePhone(a.getJSONArray(i)); p.local=true; phones.add(0,p); }
            JSONArray ca=new JSONArray(prefs.getString("chips","[]"));
            for(int i=0;i<ca.length();i++){ Chip c=parseChip(ca.getJSONObject(i)); c.local=true; chips.add(0,c); }
        }catch(Exception ignored){}
    }
    Phone parsePhone(JSONArray a) throws Exception{
        Phone p=new Phone();
        p.name=a.getString(0); p.brand=a.getString(1); p.chipset=a.getString(2); p.os=a.getString(3);
        JSONArray vs=a.getJSONArray(4);
        for(int i=0;i<vs.length();i++){
            JSONArray v=vs.getJSONArray(i);
            p.variants.add(new double[]{v.getDouble(0),v.getDouble(1)});
        }
        return p;
    }
    Chip parseChip(JSONObject o) throws Exception{
        Chip c=new Chip();
        c.code=o.getString("code"); c.type=o.optString("type"); c.storage=o.optDouble("storage",0);
        c.ram=o.isNull("ram")?null:o.getDouble("ram");
        c.balls=o.isNull("balls")?null:o.getInt("balls");
        c.tech=o.optString("tech"); c.dram=o.optString("dram"); c.mfr=o.optString("mfr");
        c.source=o.optString("source"); c.verified=o.optBoolean("verified");
        return c;
    }
    String readAsset(String name) throws Exception{
        InputStream in=getAssets().open(name);
        ByteArrayOutputStream bos=new ByteArrayOutputStream();
        byte[] buf=new byte[65536]; int n;
        while((n=in.read(buf))>0) bos.write(buf,0,n);
        in.close();
        return bos.toString("UTF-8");
    }
    void loadData(){
        try{
            JSONObject root=new JSONObject(readAsset("data.json"));
            JSONArray pa=root.getJSONArray("phones");
            for(int i=0;i<pa.length();i++) phones.add(parsePhone(pa.getJSONArray(i)));
            JSONArray ca=root.getJSONArray("chips");
            for(int i=0;i<ca.length();i++)
                try{ chips.add(parseChip(ca.getJSONObject(i))); }catch(Exception ignored){}
        }catch(Exception e){
            Toast.makeText(this,"تعذر تحميل البيانات",Toast.LENGTH_LONG).show();
        }
        try{
            JSONObject im=new JSONObject(readAsset("images.json"));
            Iterator<String> keys=im.keys();
            while(keys.hasNext()){ String k=keys.next(); imageSlugs.put(k,im.getString(k)); }
        }catch(Exception ignored){}
    }
}
