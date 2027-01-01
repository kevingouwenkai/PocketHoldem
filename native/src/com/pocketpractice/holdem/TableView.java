package com.pocketpractice.holdem;

import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import java.io.InputStream;
import java.io.IOException;

/** Offline table. Private cards may only be painted for the hero or a live showdown hand. */
final class TableView extends View {
    private static final int ACTIVE=0xff005642;
    private static final int INK=0xff181818, GRAY=0xff707070, GREEN=0xff08795b,
        RED=0xffcd3845, LIGHT=0xff929292, WHITE=0xffffffff;
    private static final String[] FACES={"2","3","4","5","6","7","8","9","10","J","Q","K","A"};
    private static final String[] SUITS={"黑桃","红桃","方块","梅花"};
    private static final float[][] SIX={{.13f,.68f},{.13f,.25f},{.5f,.115f},{.87f,.25f},{.87f,.68f}};
    private static final float[][] NINE={{.225f,.835f},{.128f,.65f},{.128f,.25f},{.34f,.108f},
        {.66f,.108f},{.872f,.25f},{.872f,.65f},{.775f,.835f}};
    private final MainActivity activity;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint image=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Typeface medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private final RectF box=new RectF();
    private final Path round=new Path();
    private final DashPathEffect dash=new DashPathEffect(new float[]{3,2.6f},0);
    private final ColorFilter red=new PorterDuffColorFilter(RED,PorterDuff.Mode.SRC_IN);
    private final Bitmap[] portraits=new Bitmap[9], suits=new Bitmap[4];
    private final Bitmap coins;
    private final float density;
    private final RectF[] seats=new RectF[9];
    private Game g;
    private int pressed=-1;
    private float w,h;
    private boolean nine;

    TableView(MainActivity a) {
        super(a);
        activity=a;
        density=getResources().getDisplayMetrics().density;
        coins=asset("Coins");
        String[] icons={"Spade","Heart","Diamond","Club"};
        for(int i=0;i<4;i++) suits[i]=asset(icons[i]);
        for(int i=1;i<=8;i++) { portraits[i]=asset("face"+i); seats[i]=new RectF(); }
        setClickable(true);
        setFocusable(true);
    }
    private Bitmap asset(String name) {
        try(InputStream in=getContext().getAssets().open(name+".png")){
            return BitmapFactory.decodeStream(in);
        }catch(IOException ex){throw new IllegalStateException("Missing "+name,ex);}
    }
    private String bb(int chips){
        return g.tournament?String.valueOf(chips):(chips/g.bb)+(chips%g.bb==0?"":".5")+" BB";
    }
    private static String label(int c){return SUITS[c/13]+FACES[c%13];}
    void setGame(Game game) {
        g=game;
        nine=g.players.length==9;
        StringBuilder desc=new StringBuilder("底池 ").append(bb(g.pot)).append("，公共牌 ");
        if(g.board.length==0) desc.append("未发");
        for(int c:g.board) desc.append(label(c)).append(" ");
        desc.append("，手牌 ");
        for(int c:g.players[0].cards) desc.append(label(c)).append(" ");
        desc.append("，位置 ").append(g.players[0].pos).append("，剩余 ").append(bb(g.players[0].stack));
        if(g.actor>=0)desc.append("，轮到").append(g.players[g.actor].name);
        setContentDescription(desc);
        invalidate();
    }
    private static float clamp(float v,float lo,float hi){return Math.max(lo,Math.min(v,hi));}
    private void fill(int color){
        p.setStyle(Paint.Style.FILL);p.setColor(color);
    }
    private void stroke(int color,float thickness){
        p.setStyle(Paint.Style.STROKE);p.setColor(color);p.setStrokeWidth(thickness);
    }
    private float width(String s,float size,Typeface face){
        p.setTypeface(face);p.setTextSize(size);return p.measureText(s);
    }
    private void text(Canvas c,String s,float x,float y,float size,int color,Typeface face,float max){
        if(s==null || s.isEmpty()) return;
        float l=width(s,size,face);
        if(l>max)p.setTextSize(size*max/l);
        p.setTextAlign(Paint.Align.CENTER);
        fill(color);
        c.drawText(s,x,y-(p.ascent()+p.descent())*.5f,p);
    }
    private void bitmap(Canvas c,Bitmap b,float x,float y,float size){
        float r=size/2;
        box.set(x-r,y-r,x+r,y+r);
        c.drawBitmap(b,null,box,image);
    }
    private void card(Canvas c,int id,float x,float y,float height){
        float half=height*.365f,r=height*.127f;
        box.set(x-half,y-height/2,x+half,y+height/2);
        if(id<0){
            stroke(0xffd2d2d2,1);
            p.setPathEffect(dash);
            c.drawRoundRect(box,r,r,p);
            p.setPathEffect(null);
            return;
        }
        box.offset(0,1.25f); fill(0x0c000000); c.drawRoundRect(box,r,r,p); box.offset(0,-1.25f);
        fill(WHITE); c.drawRoundRect(box,r,r,p);
        stroke(0xffdddddd,.8f); c.drawRoundRect(box,r,r,p);
        int suit=id/13;
        boolean warm=suit==1 || suit==2;
        text(c,FACES[id%13],x,y-height*.16f,height*.38f,warm?RED:INK,Typeface.DEFAULT_BOLD,half*1.7f);
        image.setColorFilter(warm?red:null);
        bitmap(c,suits[suit],x,y+height*.2f,height*.285f);
        image.setColorFilter(null);
    }
    private void face(Canvas c,int id,float x,float y,float size,boolean active,boolean folded){
        float r=size*.5f;
        if(active){fill(GREEN);c.drawCircle(x,y,r+3.4f,p);}
        fill(WHITE);c.drawCircle(x,y,r+1.9f,p);
        fill(folded?0xfff3f3f3:0xffebeded);c.drawCircle(x,y,r,p);
        c.save(); round.reset(); round.addCircle(x,y,r,Path.Direction.CW); c.clipPath(round);
        image.setAlpha(folded?74:255);
        bitmap(c,portraits[id],x,y,size);
        image.setAlpha(255);
        c.restore();
        if(g.button==id){
            float bx=x+r, by=y+r*.55f, rr=Math.min(8.4f,r*.49f);
            fill(WHITE);c.drawCircle(bx,by,rr,p);
            stroke(0xffc9c9c9,.8f);c.drawCircle(bx,by,rr,p);
            text(c,"D",bx,by,rr*1.23f,folded?LIGHT:INK,Typeface.DEFAULT_BOLD,rr*1.75f);
        }
    }
    private void seat(Canvas c,int i,float x,float y){
        Game.Player v=g.players[i];
        boolean won=g.payouts[i]>0, acting=g.actor==i;
        float s=clamp(h*.0675f,nine?20:23,nine?37:43);
        float f=clamp(9.3f+(h-275)*.011f,9.3f,nine?12:12.5f), line=f*1.24f;
        float width=Math.min(92,w*(nine?.205f:.246f));
        float height=s+line*3+2;
        y=clamp(y,4+height*.5f,h-height*.5f-3);
        float top=y-height/2, cy=top+s/2;
        seats[i].set(x-width/2,top,x+width/2,top+height);
        if(acting){
            box.set(seats[i]);box.inset(1,-2);
            fill(0xffe3f7ef);c.drawRoundRect(box,10,10,p);
            stroke(ACTIVE,2.5f);c.drawRoundRect(box,10,10,p);
            float label=top+height-line;
            box.set(x-width/2+2,label,x+width/2-2,top+height+1);
            fill(ACTIVE);c.drawRoundRect(box,6,6,p);
            c.drawRect(box.left,label,box.right,label+line*.55f,p);
        }
        if(g.showdown&&!v.folded){
            float ch=clamp(s,24,40);
            for(int k=0;k<2;k++) card(c,v.cards[k],x+(k==0?-1:1)*(ch*.365f+1),cy,ch);
        }else face(c,i,x,cy,s,acting||won,v.folded);
        float by=top+s+2+line*.5f;
        float ps=f*.86f;
        float n=width(v.name,f,medium),pos=width(v.pos,ps,Typeface.DEFAULT);
        float scale=Math.min(1,(width-1)/(n+pos+3));
        text(c,v.name,x-(pos*scale+3)/2,by,f*scale,v.folded?LIGHT:INK,medium,width);
        text(c,v.pos,x+(n*scale+3)/2,by,ps*scale,v.folded?LIGHT:GRAY,Typeface.DEFAULT,width);
        text(c,bb(v.stack),x,by+line,f,v.folded?LIGHT:0xff484848,Typeface.DEFAULT,width);
        String state=g.ranks[i]>1?"第 "+g.ranks[i]+" 名":won?"赢 "+bb(g.payouts[i]):v.folded?"弃牌":v.allin?"全下":acting?"行动中":v.last;
        text(c,state,x,by+2*line,acting?f:f*.98f,acting?WHITE:v.folded?LIGHT:GREEN,acting?Typeface.DEFAULT_BOLD:medium,width-4);
    }
    private void community(Canvas c){
        float ch=Math.min(clamp(h*.117f,39,75),w*.173f);
        float gap=Math.min(5,ch*.085f), cy=h*(nine?.456f:.465f);
        float ty=cy-ch/2-clamp(h*.037f,13,22);
        float size=clamp(h*.031f,12,14),number=size*1.32f;
        String amount=bb(g.pot).replace(" BB","");
        float a=width("底池",size,medium),b=width(amount,number,Typeface.DEFAULT_BOLD),d=width(g.tournament?"筹码":"BB",size,medium);
        float x=(w-(size+3+a+b+d+14))/2;
        bitmap(c,coins,x+size*.5f+1,ty,size+2);
        x+=size+8;
        text(c,"底池",x+a/2,ty,size,INK,medium,a+1);x+=a+4;
        text(c,amount,x+b/2,ty,number,INK,Typeface.DEFAULT_BOLD,b+1);x+=b+5;
        text(c,g.tournament?"筹码":"BB",x+d/2,ty,size,INK,medium,d+1);
        for(int i=0;i<5;i++)card(c,i<g.board.length?g.board[i]:-1,w/2+(i-2)*(ch*.73f+gap),cy,ch);
        int live=0;
        for(Game.Player v:g.players)if(!v.folded) live++;
        String state=g.done?(g.showdown?"摊牌":"本手结束"):live+" 人在局";
        if(g.tournament&&!g.done)state=MainActivity.STREETS[g.street]+" · "+state;
        text(c,state,w/2,cy+ch/2+clamp(h*.031f,10,18),clamp(h*.026f,10,12),GRAY,Typeface.DEFAULT,w*.4f);
    }
    private void hero(Canvas c){
        Game.Player me=g.players[0];
        float f=clamp(11.5f+(h-275)*.012f,11.5f,14.5f);
        if(me.cards.length==0){
            text(c,"你 · 第 "+g.ranks[0]+" 名",w/2,h-40,f,INK,medium,w*.65f);
            return;
        }
        float ty=h-f*.65f-6, sy=ty-f*1.36f;
        float height=Math.min(clamp(h*(nine?.139f:.152f),44,nine?85:98),w*(nine?.205f:.26f));
        float cy=sy-height/2-f*1.42f;
        if(g.actor==0){
            float half=height*.795f+5;
            box.set(w/2-half,cy-height*.54f-3,w/2+half,cy+height*.54f+3);
            fill(0xffe3f7ef);c.drawRoundRect(box,11,11,p);
            stroke(ACTIVE,2.7f);c.drawRoundRect(box,11,11,p);
        }
        for(int j=0;j<2;j++){
            float sign=j*2-1,x=w/2+sign*(height*.365f+1.5f);
            c.save(); c.rotate(sign*4,x,cy);
            card(c,me.cards[j],x,cy,height);
            if(me.folded){fill(0x80ffffff);c.drawRoundRect(x-height*.366f,cy-height/2,x+height*.366f,cy+height/2,height*.127f,height*.127f,p);}
            c.restore();
        }
        int a=me.cards[0], b=me.cards[1];
        String hand=g.board.length>0?Game.name(me.cards,g.board):a%13==b%13?"口袋对 "+FACES[a%13]+FACES[b%13]:
            a/13==b/13?"同花起手":"非同花起手";
        if(me.folded)hand="已弃牌";
        else if(!g.done)hand+=me.allin?" · 全下":me.bet>0?" · 已投 "+bb(me.bet):"";
        text(c,"你 · "+me.pos+"   "+bb(me.stack),w/2,sy,f,INK,medium,w*(nine?.40f:.64f));
        text(c,hand,w/2,ty,f*.85f,GRAY,Typeface.DEFAULT,w*.58f);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(g==null)return;
        c.save();
        c.scale(density,density);
        w=getWidth()/density;
        h=getHeight()/density;
        float factor=Math.min(1,Math.min(w/320,h/270));
        if(factor<=0){c.restore();return;}
        c.scale(factor,factor); w/=factor;h/=factor;
        box.set(w*.09f,h*.09f,w*.91f,h*(nine?.86f:.88f));
        float rx=box.width()*.48f,ry=box.height()*.37f;
        fill(0xfff6f6f6);c.drawRoundRect(box,rx,ry,p);
        stroke(0xffededed,1); c.drawRoundRect(box,rx,ry,p);
        float[][] coords=nine?NINE:SIX;
        for(int i=1;i<g.players.length;i++){
            float y=coords[i-1][1];
            if(nine && h<375){
                if(i==1||i==8)y=.877f;
                if(i==2||i==7)y=.645f;
            }
            seat(c,i,w*coords[i-1][0],h*y);
        }
        community(c);
        hero(c);
        c.restore();
    }
    private int findSeat(MotionEvent ev){
        if(g==null||getWidth()==0||getHeight()==0)return -1;
        float x=ev.getX()*w/getWidth(),y=ev.getY()*h/getHeight();
        for(int i=1;i<g.players.length;i++)if(seats[i].contains(x,y))return i;
        return -1;
    }
    @Override public boolean onTouchEvent(MotionEvent ev){
        switch(ev.getActionMasked()){
            case MotionEvent.ACTION_DOWN: pressed=findSeat(ev);return pressed>0;
            case MotionEvent.ACTION_CANCEL: pressed=-1;break;
            case MotionEvent.ACTION_UP:
                if(pressed>0 && pressed==findSeat(ev))performClick();
                pressed=-1;
                break;
        }
        return true;
    }
    @Override public boolean performClick(){
        super.performClick();
        if(g!=null&&pressed>0&&pressed<g.players.length)activity.showPlayer(pressed);
        return true;
    }
}
