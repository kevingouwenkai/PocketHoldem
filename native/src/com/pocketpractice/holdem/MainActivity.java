package com.pocketpractice.holdem;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import java.util.*;
import java.util.concurrent.*;

@SuppressWarnings("deprecation")
public final class MainActivity extends Activity {
    static final int BLACK=0xff181818, GRAY=0xff686868, RULE=0xffe9e9e9, GREEN=0xff06775a, WHITE=Color.WHITE, PALE=0xfff3f3f3;
    static final String[] LEVELS={"完整提示","只看概率","自主练习"}, SPEEDS={"慢速","标准","快速"}, STREETS={"翻牌前","翻牌","转牌","河牌"};
    static final int[] DELAYS={880,470,170};
    final Map<String,Bitmap> bitmaps=new HashMap<>();
    final Handler main=new Handler(Looper.getMainLooper());
    final ExecutorService executor=Executors.newSingleThreadExecutor();
    SharedPreferences prefs;
    Game g;
    int size, speed, level, revision;
    boolean resumed, teaching, busy;
    long last;
    FrameLayout root,content,overlay;
    LinearLayout screen,bar,line,dock,sheet;
    TableView table;
    Coach.Result hint;
    final Runnable ai=()->{
        if(resumed && overlay==null && !g.done && g.actor>0) {
            g.ai(); render();
        }
    };
    int dp(float f){return Math.round(getResources().getDisplayMetrics().density*f);}
    int winH(){int h=screen.getHeight();return h==0||h>dp(710)?2:h>dp(615)?1:0;}
    LinearLayout group(boolean vertical){
        LinearLayout v=new LinearLayout(this);
        v.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        v.setGravity(vertical?Gravity.CENTER_HORIZONTAL:Gravity.CENTER_VERTICAL);
        return v;
    }
    void add(LinearLayout row,View v,int w,int h,float wt) {
        row.addView(v,new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h),wt));
    }
    void full(LinearLayout row,View v,int h){add(row,v,-1,h,0);}
    void gap(LinearLayout row,int dim){add(row,new Space(this),dim,dim,0);}
    void flex(LinearLayout row){add(row,new Space(this),0,0,1);}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    GradientDrawable shape(int color,int radius,boolean outline) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);d.setCornerRadius(dp(radius));
        if(outline)d.setStroke(Math.max(1,dp(.8f)),0xffd8d8d8);
        return d;
    }
    void click(View v,int color,int radius,boolean border,Runnable r) {
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(color==BLACK?0x40ffffff:0x19000000),shape(color,radius,border),shape(WHITE,radius,false)));
        v.setFocusable(true);v.setClickable(true);
        v.setOnClickListener(ignored->r.run());
    }
    TextView txt(String s,float font,int color,boolean bold) {
        TextView v=new TextView(this);
        v.setText(s);v.setTextColor(color);v.setTextSize(TypedValue.COMPLEX_UNIT_DIP,font);
        v.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        v.setIncludeFontPadding(false);v.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        return v;
    }
    Bitmap bitmap(String name){
        if(!bitmaps.containsKey(name)){
            try(java.io.InputStream input=getAssets().open(name+".png")){
                bitmaps.put(name,BitmapFactory.decodeStream(input));
            }catch(Exception ignored){}
        }
        return bitmaps.get(name);
    }
    ImageView icon(String name) {
        ImageView v=new ImageView(this);v.setImageBitmap(bitmap(name));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);return v;
    }
    ImageView ib(String name, String desc,Runnable r) {
        ImageView v=icon(name);v.setContentDescription(desc);
        click(v,0,22,false,r);pad(v,11,11);return v;
    }
    TextView button(String label,int bg,Runnable task) {
        TextView t=txt(label,15,bg==BLACK?WHITE:BLACK,true);t.setGravity(Gravity.CENTER);
        click(t,bg,28,bg==WHITE,task);pad(t,3,2);return t;
    }
    String bb(int value){return (value%2==0?String.valueOf(value/2):String.valueOf(value/2.0))+" BB";}
    String pct(double v){return String.format(Locale.US,"%.1f",100*v).replaceAll("\\.0$","")+"%";}
    String title(int n){return n==6?"六人桌":"九人桌";}
    boolean myTurn(){return !g.done&&g.actor==0;}
    void switchTo(int n,boolean reset){
        size=n;
        String raw=reset?null:prefs.getString("table"+n,null);
        g=null;
        if(raw!=null)try{g=Game.load(raw);}catch(Exception ignored){}
        if(g==null||g.players.length!=n)g=Game.create(n);
        close();render();
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("sessions",MODE_PRIVATE);
        speed=prefs.getInt("speed",1);level=prefs.getInt("level",0);
        root=new FrameLayout(this);root.setBackgroundColor(WHITE);
        content=new FrameLayout(this);
        root.addView(content,new FrameLayout.LayoutParams(-1,-1));setContentView(root);
        Window w=getWindow();
        w.setNavigationBarColor(WHITE);w.setStatusBarColor(WHITE);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR|View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        if(Build.VERSION.SDK_INT>=30){
            w.setDecorFitsSystemWindows(false);
            w.setNavigationBarContrastEnforced(false);
            root.setOnApplyWindowInsetsListener((view,insets)->{
                Insets x=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                view.setPadding(x.left,x.top,x.right,x.bottom);
                return WindowInsets.CONSUMED;
            });
            root.requestApplyInsets();
        }
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,this::back);
        screen=group(true);content.addView(screen,new FrameLayout.LayoutParams(Math.min(dp(535),getResources().getDisplayMetrics().widthPixels),-1,Gravity.CENTER));
        bar=group(false);line=group(false);table=new TableView(this);dock=group(true);
        full(screen,bar,-2);full(screen,line,-2);add(screen,table,-1,0,1);full(screen,dock,-2);
        switchTo(prefs.getInt("size",6)==9?9:6,false);
        screen.addOnLayoutChangeListener((v,a,b,c,d,oa,ob,oc,od)->{
            if(d-b!=od-ob)main.post(()->{header();controls();});
        });
    }
    @Override public void onPause(){resumed=false;main.removeCallbacks(ai);super.onPause();}
    @Override public void onResume(){super.onResume();resumed=true;schedule();}
    @Override public void onDestroy(){revision++;executor.shutdownNow();main.removeCallbacksAndMessages(null);super.onDestroy();}
    @Override public void onBackPressed(){back();}
    void back(){
        if(overlay!=null){close();return;}
        if(teaching){teaching=false;header();controls();return;}
        moveTaskToBack(true);
    }
    void schedule(){
        main.removeCallbacks(ai);
        if(resumed&&overlay==null&&!g.done&&g.actor>0)main.postDelayed(ai,DELAYS[speed]);
    }
    void render(){
        revision++;hint=null;busy=false;teaching=false;
        prefs.edit().putInt("size",size).putInt("speed",speed).putInt("level",level).putString("table"+size,g.save()).apply();
        header();table.setGame(g);controls();schedule();
    }

    void header(){
        bar.removeAllViews();line.removeAllViews();
        bar.setPadding(dp(7),winH()==2?dp(5):0,dp(7),0);
        add(bar,ib("PanelLeft","练习设置",this::menu),44,44,0);
        LinearLayout sel=group(false);
        add(sel,txt(title(size),18,BLACK,true),-2,-1,0);gap(sel,4);
        add(sel,icon("ChevronDown"),16,16,0);click(sel,0,20,false,this::tables);pad(sel,5,0);
        add(bar,sel,-2,44,0);flex(bar);
        add(bar,ib("History","本手记录",this::history),44,44,0);
        add(bar,ib("Pause","暂停",this::pause),44,44,0);
        line.setVisibility(teaching&&winH()==0?View.GONE:View.VISIBLE);
        pad(line,18,0);
        int h=winH()==2?36:27;
        add(line,txt("第 "+g.hand+" 手",12,GRAY,false),-2,h,0);
        flex(line);
        for(int i=0;i<4;i++){
            gap(line,13);
            TextView label=txt(STREETS[i],12.5f,i==g.street?BLACK:0xff888888,i==g.street);
            if(i==g.street)label.setPaintFlags(label.getPaintFlags()|Paint.UNDERLINE_TEXT_FLAG);
            add(line,label,-2,h,0);
        }
    }
    void analyze(){
        if(!myTurn())return;
        if(level<2){teaching=!teaching;header();controls();if(!teaching)return;}
        if(hint!=null){if(level==2)explain();return;}
        if(busy)return;
        busy=true;
        int rev=revision;
        Game snapshot=g.view(0);
        executor.execute(()->{
            Coach.Result result=Coach.analyze(snapshot);
            main.post(()->{
                if(rev!=revision||isDestroyed())return;
                busy=false;hint=result;
                if(level==2&&overlay==null&&resumed)explain();
                else controls();
            });
        });
    }
    TextView link(String t,Runnable r){
        TextView x=txt(t,13,GRAY,false);x.setGravity(Gravity.CENTER);
        click(x,0,14,false,r);pad(x,5,1);return x;
    }
    void action(String type,int amount){
        if(!myTurn())return;
        close();last=SystemClock.elapsedRealtime();g.act(type,amount);render();
    }
    void controls(){
        dock.removeAllViews();
        boolean tight=winH()==0;
        dock.setPadding(dp(15),0,dp(15),dp(tight?6:12));
        full(dock,divider(),1);
        LinearLayout top=group(false);full(dock,top,tight?43:52);
        LinearLayout choices=group(false);
        if(g.done){
            ArrayList<String> names=new ArrayList<>();
            for(Game.Player p:g.players)if(g.payouts[p.id]>0)names.add(p.name);
            int net=g.payouts[0]-g.players[0].total;
            LinearLayout result=group(true);result.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            full(result,txt(names.size()==1?names.get(0)+"赢得 "+bb(g.pot):names.size()+" 人分池",15,BLACK,true),-2);
            full(result,txt((g.players[0].folded?"你已弃牌":g.showdown?Game.name(g.players[0].cards,g.board):"其他玩家均已弃牌")+" · 本手 "+(net>0?"+":"")+bb(net),12,GRAY,false),-2);
            add(top,result,0,-1,1);add(top,link("详情  ›",this::result),60,-1,0);
            add(choices,button("下一手",BLACK,()->{if(unlocked()){g.next();render();}}),0,-1,1);
        }else if(!myTurn()){
            Game.Player p=g.players[g.actor];
            add(top,txt(p.name+" 正在行动",14,GRAY,false),0,-1,1);add(top,txt(p.pos,13,GRAY,false),-2,-1,0);
            boolean folded=g.players[0].folded,all=g.players[0].allin;
            add(choices,button(folded?"直接下一手":all?"查看摊牌":"快进到我的回合",all||folded?BLACK:PALE,()->{
                if(!unlocked())return;
                int count=0;while(!g.done&&g.actor>0&&count++<600)g.ai();
                if(g.done&&folded)g.next();
                render();
            }),0,-1,1);
        }else{
            if(level!=2){
                LinearLayout trigger=group(false);
                add(trigger,icon("Sparkles"),18,18,0);gap(trigger,6);
                add(trigger,txt(level==0?"实时教练":"概率提示",14,BLACK,true),-2,-2,0);gap(trigger,9);
                FrameLayout track=new FrameLayout(this);
                track.setBackground(shape(teaching?GREEN:0xffdddddd,15,false));pad(track,3,3);
                View thumb=new View(this);thumb.setBackground(shape(WHITE,12,false));
                track.addView(thumb,new FrameLayout.LayoutParams(dp(18),dp(18),Gravity.CENTER_VERTICAL|(teaching?Gravity.END:Gravity.START)));
                add(trigger,track,40,24,0);gap(trigger,8);
                click(trigger,0,20,false,this::analyze);
                trigger.setContentDescription("实时教练"+(teaching?"已开启":"已关闭"));
                add(top,trigger,-2,-1,0);flex(top);
                add(top,txt("轮到你了",13,GREEN,false),-2,-1,0);
            }else{
                add(top,txt("轮到你了",14,BLACK,true),0,-1,1);
                add(top,link("查看提示",this::analyze),-2,-1,0);
            }
            if(teaching){
                LinearLayout box=group(true);
                box.setBackground(shape(0xfff5f6f6,16,false));pad(box,13,tight?4:8);
                if(hint==null)full(box,txt("正在估算本手牌…",13,GRAY,false),70);
                else{
                    LinearLayout a=group(false);
                    add(a,txt(level==1?"当前概率":hint.suggestion,15,BLACK,true),0,-1,1);
                    add(a,link("怎么算的  ›",this::explain),81,-1,0);full(box,a,tight?26:33);
                    LinearLayout mets=group(false);
                    add(mets,txt("估算权益 "+pct(hint.equity),13,GREEN,true),-2,-1,0);gap(mets,14);
                    boolean first=g.street==0;
                    if(first)for(Game.Action ac:g.history)if("raise".equals(ac.type)||"call".equals(ac.type))first=false;
                    add(mets,txt(first?"位置 "+g.players[0].pos:hint.threshold>0?"跟注门槛 "+pct(hint.threshold):"过牌无需投入",13,BLACK,false),-2,-1,0);
                    full(box,mets,20);
                    if(!TextUtils.isEmpty(hint.draw))full(box,txt(hint.draw,12,GREEN,false),19);
                    if(level==0 && (!tight||TextUtils.isEmpty(hint.draw))){
                        TextView reason=txt(hint.reason,13,GRAY,false);
                        reason.setMaxLines(2);reason.setEllipsize(TextUtils.TruncateAt.END);pad(reason,0,2);full(box,reason,-2);
                    }
                }
                full(dock,box,-2);gap(dock,tight?5:10);
            }
            Game.Legal l=g.legal();
            if(l.fold){add(choices,button("弃牌",WHITE,()->action("fold",0)),0,-1,1);gap(choices,9);}
            if(l.check)add(choices,button("过牌",PALE,()->action("check",0)),0,-1,1);
            else{
                TextView t=button((l.call==g.players[0].stack?"全下跟注":"跟注")+"\n"+bb(l.call),PALE,()->action("call",0));
                t.setTextSize(TypedValue.COMPLEX_UNIT_DIP,14);
                add(choices,t,0,-1,1);
            }
            if(l.raise){gap(choices,9);add(choices,button(g.bet>0?"加注":"下注",BLACK,this::raise),0,-1,1);}
        }
        full(dock,choices,tight?46:52);
    }
    boolean unlocked(){return SystemClock.elapsedRealtime()-last>275;}
    View divider(){View v=new View(this);v.setBackgroundColor(RULE);return v;}

    void close(){
        if(overlay!=null){content.removeView(overlay);overlay=null;sheet=null;}
        screen.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        schedule();
    }
    void panel(String name){
        close();main.removeCallbacks(ai);
        screen.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        overlay=new FrameLayout(this);overlay.setBackgroundColor(0x58000000);
        overlay.setOnClickListener(v->close());
        LinearLayout card=group(true);
        card.setClickable(true);
        GradientDrawable d=shape(WHITE,0,false);int r=dp(25);
        d.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});card.setBackground(d);
        card.setPadding(dp(17),dp(10),dp(17),0);
        LinearLayout head=group(false);head.setPadding(dp(4),0,0,0);
        add(head,txt(name,19,BLACK,true),0,-1,1);add(head,ib("X","关闭",this::close),44,44,0);
        full(card,head,50);
        ScrollView scroll=new ScrollView(this);scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        sheet=group(true);sheet.setPadding(dp(4),dp(2),dp(4),dp(23));scroll.addView(sheet);
        full(card,scroll,-2);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(Math.min(screen.getWidth(),dp(535)),-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        lp.topMargin=dp(34);overlay.addView(card,lp);content.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
    }
    void row(String icon,String title,String detail,boolean picked,Runnable r){
        LinearLayout item=group(false);
        if(icon!=null){add(item,icon(icon),21,21,0);gap(item,14);}
        LinearLayout lines=group(true);lines.setGravity(Gravity.CENTER_VERTICAL);
        full(lines,txt(title,16,BLACK,false),-2);
        if(!TextUtils.isEmpty(detail)){gap(lines,4);full(lines,txt(detail,13,GRAY,false),-2);}
        add(item,lines,0,-2,1);
        if(icon!=null||picked)add(item,icon(picked?"Check":"ChevronRight"),18,18,0);
        click(item,0,9,false,r);pad(item,1,13);item.setMinimumHeight(dp(52));
        full(sheet,item,-2);full(sheet,divider(),1);
    }
    void note(String value){
        TextView p=txt(value,14.5f,0xff454545,false);
        p.setTextIsSelectable(false);p.setLineSpacing(dp(3),1f);pad(p,0,7);full(sheet,p,-2);
    }
    void heading(String s){TextView x=txt(s,15.5f,BLACK,true);pad(x,0,7);full(sheet,x,-2);}
    void cta(String s,Runnable r){gap(sheet,12);full(sheet,button(s,BLACK,r),50);}
    void tables(){
        panel("选择牌桌");
        for(int n:new int[]{6,9})row(null,title(n),size==n?"当前牌桌":prefs.contains("table"+n)?"继续练习":"100 BB 起始筹码",size==n,()->switchTo(n,false));
        note("两张牌桌分别保存进度，可以随时切换。");
    }
    void pause(){
        panel("练习已暂停");
        heading(title(size)+" · 第 "+g.hand+" 手");
        note(STREETS[g.street]+" · 底池 "+bb(g.pot));
        cta("继续练习",this::close);
    }
    void history(){
        panel("第 "+g.hand+" 手 · 行动记录");
        for(String s:g.log)note(s);
        sheet.post(()->{if(sheet!=null&&sheet.getParent() instanceof ScrollView)((ScrollView)sheet.getParent()).fullScroll(View.FOCUS_DOWN);});
    }
    void explain(){
        if(hint==null)return;
        panel(level==1?"概率怎么算":hint.suggestion);
        heading("估算权益 "+pct(hint.equity)+"     "+(hint.threshold>0?"跟注门槛 "+pct(hint.threshold):"过牌无需投入"));
        if(level!=1)note(hint.reason);
        for(String s:hint.details)note(s);
        cta("回到牌桌",this::close);
    }
    void showPlayer(int id){
        if(overlay!=null||id<=0||id>=size)return;
        Game.Player p=g.players[id];
        panel(p.name+" · "+p.pos);heading(p.style+"型");
        note(p.style.startsWith("紧")?"入池比较谨慎。"+(p.style.endsWith("凶")?"入池后倾向主动下注、加注。":"面对较大压力容易弃牌。"):
          "参与的起手牌较多。"+(p.style.endsWith("凶")?"喜欢主动下注和加注。":"喜欢跟注看牌。"));
        note("剩余筹码  "+bb(p.stack)+"     本手投入  "+bb(p.total));
        cta("回到牌桌",this::close);
    }
    void result(){
        panel("本手结算");
        for(Game.Player p:g.players)if(!p.folded){
            String cards=g.showdown?card(p.cards[0])+"  "+card(p.cards[1])+"   "+Game.name(p.cards,g.board):"未摊牌获胜";
            note(p.name+"    "+cards+"    "+bb(g.payouts[p.id]));
        }
        full(sheet,divider(),1);int k=0;
        for(Game.Pot pot:g.pots){
            ArrayList<String> s=new ArrayList<>();
            for(int id:pot.winners)s.add(g.players[id].name);
            note((k==0?"主池":"边池 "+k)+" "+bb(pot.amount)+" 分给"+TextUtils.join("、",s));k++;
        }
        row("History","本手记录","",false,this::history);
    }
    String card(int c){return "♠♥♦♣".charAt(c/13)+(c%13==8?"10":String.valueOf("23456789TJQKA".charAt(c%13)));}
    void menu(){
        panel("随手德扑");
        row("UsersRound","选择牌桌",title(size),false,this::tables);
        row("Sparkles","教练提示",LEVELS[level],false,()->options(true));
        row("Gauge","对手行动速度",SPEEDS[speed],false,()->options(false));
        row("BookOpen","玩法与位置","",false,this::guide);
        row("RotateCcw","重新开桌","",false,()->{
            panel("重新开桌？");note("当前"+title(size)+"的筹码和手牌将重置。另一桌会保留。");
            cta("重新开桌",()->switchTo(size,true));
        });
        note("离线练习 · 虚拟筹码 · 1.0");
    }
    void options(boolean teachingMode){
        panel(teachingMode?"教练提示":"对手行动速度");
        final String[] info={"给出建议、概率和理由","只看概率，自己判断打法","隐藏开关，按需查看详细提示"};
        for(int i=0;i<3;i++){
            final int n=i;
            row(null,teachingMode?LEVELS[i]:SPEEDS[i],teachingMode?info[i]:"",(teachingMode?level:speed)==i,()->{
                if(teachingMode)level=n;else speed=n;
                close();render();
            });
        }
        if(teachingMode)note("每次行动前，提示默认收起。教练只看你的底牌和公开信息。");
    }
    void guide(){
        panel("玩法与位置");
        heading("牌桌与操作");
        note("每人从 100 BB 开始。1 BB 是一个大盲注，小盲为 0.5 BB。输光后下一手自动补足。用两张底牌和五张公共牌选出最好的五张。");
        note("过牌不用投入，跟注需要补足差额。加注到的金额包含本轮已投筹码。先选择金额，再按确认。点击头像可以了解对手风格。");
        heading("位置与行动顺序");
        note("BTN 是庄家，SB、BB 是小盲和大盲。UTG 和 UTG+1 属于前位，MP、LJ 在中间，HJ、CO 靠近庄位。翻牌前从大盲左侧开始，翻牌后从庄家左侧开始，均按顺时针行动。");
        heading("如何看概率");
        note("权益是摊牌时你预计分到的底池份额。跟注门槛等于需要补的筹码除以跟注后有资格争夺的底池。行动建议还会考虑位置与对手的下注。");
        note("四二法则用补牌数乘 2% 估算下一张的命中率，乘 4% 估算从翻牌看到河牌的命中率。成牌不一定能赢。");
        heading("牌型从大到小");
        note("同花顺、四条、葫芦、同花、顺子、三条、两对、一对、高牌。");
        note("头像 Notionists by Zoish · 图标 Lucide");
    }

    void raise(){
        if(!myTurn()||!g.legal().raise)return;
        Game.Legal l=g.legal();String label=g.bet>0?"加注到":"下注";panel(label);
        int start=g.street==0?(g.bet<=2?5:g.bet*3):g.bet+(g.pot+l.call+1)/2;
        final int[] amount={Math.max(l.min,Math.min(l.max,start))};
        SeekBar range=new SeekBar(this);range.setMax(l.max-l.min);
        range.setThumbTintList(android.content.res.ColorStateList.valueOf(BLACK));
        range.setProgressTintList(android.content.res.ColorStateList.valueOf(BLACK));
        LinearLayout step=group(false);
        add(step,ib("Minus","减少 0.5 BB",()->range.setProgress(range.getProgress()-1)),44,44,0);
        TextView show=txt("",27,BLACK,true);show.setGravity(Gravity.CENTER);add(step,show,0,54,1);
        add(step,ib("Plus","增加 0.5 BB",()->range.setProgress(range.getProgress()+1)),44,44,0);
        full(sheet,step,60);full(sheet,range,42);
        LinearLayout limits=group(false);
        add(limits,txt("最小 "+bb(l.min),12,GRAY,false),0,-1,1);
        add(limits,txt("最大 "+bb(l.max),12,GRAY,false),-2,-1,0);full(sheet,limits,22);gap(sheet,14);
        LinearLayout quick=group(false);
        boolean pre=g.street==0&&g.bet==g.bb;
        int pot=g.pot+l.call;
        int[] values=pre?new int[]{5,6,8,l.max}:new int[]{g.bet+Math.round(pot/3f),g.bet+Math.round(pot/2f),g.bet+pot,l.max};
        String[] shortcuts=pre?new String[]{"2.5 BB","3 BB","4 BB","全下"}:new String[]{"1/3 池","半池","满池","全下"};
        for(int i=0;i<4;i++){
            int v=values[i];
            TextView t=button(shortcuts[i],PALE,()->range.setProgress(v-l.min));
            t.setTextSize(TypedValue.COMPLEX_UNIT_DIP,13);
            if(v<l.min||v>l.max){t.setEnabled(false);t.setAlpha(.35f);}
            if(i!=0)gap(quick,6);add(quick,t,0,44,1);
        }
        full(sheet,quick,44);
        TextView after=txt("",13,GRAY,false);after.setGravity(Gravity.CENTER);full(sheet,after,52);
        TextView apply=button("",BLACK,()->action("raise",amount[0]));full(sheet,apply,51);
        Runnable refresh=()->{
            String total=bb(amount[0]);show.setText(total);
            range.setContentDescription(label+total);
            after.setText("本次投入 "+bb(amount[0]-g.players[0].bet)+"，剩余 "+bb(l.max-amount[0]));
            apply.setText("确认"+(amount[0]==l.max?"全下":label)+" "+total);
        };
        range.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean user){amount[0]=l.min+p;refresh.run();}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        range.setProgress(amount[0]-l.min);refresh.run();
    }
}
