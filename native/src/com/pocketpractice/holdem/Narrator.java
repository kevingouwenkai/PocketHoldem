package com.pocketpractice.holdem;

import java.util.ArrayList;

/** Pure, bounded snapshots. Never hooks Game.act or replays a saved history. */
public final class Narrator {
    public enum Fx { CARDS, CHIPS, MUCK, KNOCK, TURN, AWARD }
    static final String[] STAGE={"翻牌前","翻牌","转牌","河牌"};
    static final String[] UNITS={"","十","百","千","万"};
    public static String num(int n){
        if(n==0)return "零";
        if(n>=100000)return String.valueOf(n);
        String digits=Integer.toString(n);
        StringBuilder out=new StringBuilder();
        boolean zero=false;
        for(int j=0;j<digits.length();j++){
            int d=digits.charAt(j)-48,k=digits.length()-j-1;
            if(d==0){zero=true;continue;}
            if(zero)out.append("零");
            if(!(j==0 && k==1 && d==1))out.append("零一二三四五六七八九".charAt(d));
            out.append(UNITS[k]);zero=false;
        }
        return out.toString();
    }
    public static String amount(Game g,int n){
        if(g.tournament)return num(n);
        return (n==1?"半":num(n/2)+(n%2==0?"":"点五"))+"个大盲";
    }
    public static String move(Game g,Game.Action a){
        String who=g.players[a.id].name;
        boolean all=g.players[a.id].allin;
        switch(a.type){
            case "fold":return who+"弃牌";
            case "check":return who+"过牌";
            case "bet":return who+(all?"全下，下注":"下注")+amount(g,a.paid);
            case "raise":return who+(all?"全下，加到":"加到")+amount(g,a.to);
            case "call":return who+(all?"全下跟":"跟了")+amount(g,a.paid);
            default:return "";
        }
    }
    static String turn(Game g){
        Game.Legal l=g.legal();
        return "到你了，"+(l.check?"可以过牌":(l.call==g.players[0].stack?"全下跟":"跟")+amount(g,l.call));
    }
    static String winner(Game g){
        ArrayList<String> wins=new ArrayList<>();
        for(Game.Player p:g.players)if(g.payouts[p.id]>0)wins.add(p.name+"拿下"+amount(g,g.payouts[p.id]));
        return String.join("，",wins);
    }
    public static String rank(Game g){
        if(g.finished()){
            for(Game.Player p:g.players)if(g.ranks[p.id]==1)
                return p.id==0?"恭喜你，拿下冠军！":p.name+"夺冠，你排第"+num(g.ranks[0])+"名";
        }
        if(g.ranks[0]>1)return "你已出局，第"+num(g.ranks[0])+"名";
        int stack=g.players[0].stack+(g.done?0:g.players[0].total),place=1;
        for(Game.Player p:g.players)if(p.stack+(g.done?0:p.total)>stack)place++;
        return "还剩"+num(g.remaining())+"人，你暂列第"+num(place);
    }
    static String blinds(Game g){return "小盲"+num(g.sb)+"，大盲"+num(g.bb);}
    public static final class Cue {
        public final Fx fx;
        public final String line;
        public final boolean priority;
        Cue(Fx fx,String line,boolean priority){this.fx=fx;this.line=line;this.priority=priority;}
    }
    public static Cue current(Game g,boolean fresh){
        if(g.done)return new Cue(null,g.tournament?rank(g):winner(g),true);
        String start=fresh&&g.tournament?"比赛开始，"+blinds(g)+"。":"";
        return new Cue(fresh?Fx.CARDS:g.actor==0?Fx.TURN:null,
            start+(g.actor==0?turn(g):fresh?"":STAGE[g.street]+"，等"+g.players[g.actor].name+"行动"),true);
    }
    public static final class Before {
        final int hand,bb,street,actions;
        final int[] ranks;
        public Before(Game g){hand=g.hand;bb=g.bb;street=g.street;actions=g.history.size();ranks=g.ranks.clone();}
        public Cue after(Game g,boolean skip,int speed){
            boolean deal=hand!=g.hand,up=deal&&g.tournament&&bb!=g.bb;
            boolean board=!deal&&street!=g.street;
            String stage=up?"升盲了，"+blinds(g)+"。":board?STAGE[g.street]+"，":"";
            StringBuilder out=new StringBuilder();
            if(g.tournament)for(Game.Player p:g.players)
                if(ranks[p.id]==0&&g.ranks[p.id]>1)out.append(p.name).append("出局，第").append(num(g.ranks[p.id])).append("名。");
            if(g.finished())return new Cue(Fx.AWARD,rank(g),true);
            if(g.done)return new Cue(Fx.AWARD,(out.length()>0?out.toString():"")+stage+winner(g),true);
            if(!deal && actions==g.history.size())return null;
            Game.Action a=deal||skip?null:g.history.get(g.history.size()-1);
            Fx fx=deal||board?Fx.CARDS:a==null?null:a.paid>0?Fx.CHIPS:"fold".equals(a.type)?Fx.MUCK:Fx.KNOCK;
            String move=a==null?"":move(g,a);
            if(g.actor==0){
                String lead=speed==2||board||move.isEmpty()?"":move+"。";
                return new Cue(fx,lead+stage+turn(g),true);
            }
            if(up||board||out.length()>0)return new Cue(fx,out.toString()+stage,true);
            return new Cue(fx,speed==2?"":move,false);
        }
    }
}
