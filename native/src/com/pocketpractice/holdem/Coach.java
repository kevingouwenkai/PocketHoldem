package com.pocketpractice.holdem;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Random;

/** Local practice coach. No deck access or opponent hole cards. */
public final class Coach {
    public static final class Result {
        public String action = "", suggestion = "", reason = "", draw = "";
        public double equity, threshold;
        public String[] details = {};
        public int to, samples;
    }

    private static final String RANK = "  23456789TJQKA";
    private static final String[] SUIT = {"黑桃", "红桃", "方块", "梅花"};
    private static final String[] GROUPS = {
        "AA KK",
        "QQ AKs AKo",
        "JJ TT AQs AQo AJs KQs",
        "99 88 ATs KJs QJs KQo AJo JTs",
        "77 66 A9s KTs QTs T9s A5s A4s",
        "55 44 A8s A7s A6s A3s A2s K9s Q9s J9s 98s 87s ATo KJo QJo",
        "33 22 K8s K7s K6s Q8s J8s T8s 97s 86s 76s 65s 54s A9o A8o KTo QTo JTo",
        "K5s K4s K3s K2s Q7s Q6s Q5s J7s T7s 96s 85s 75s 64s A7o A6o A5o A4o A3o A2o K9o K8o Q9o J9o T9o 98o",
        "Q4s Q3s Q2s J6s J5s T6s 95s 84s 74s 63s 53s 43s K7o K6o Q8o J8o T8o 97o 87o 76o"
    };
    private static final int[][] TIER = new int[52][52];
    private static final double[][] POST = {
        {}, {.095,.45,1,1,.69}, {.17,.36,.58,.86,1}, {.045,.135,.31,.64,1}
    };
    static {
        HashMap<String,Integer> map = new HashMap<>();
        for (int i=0; i<GROUPS.length; i++)
            for (String s : GROUPS[i].split(" ")) map.put(s,i);
        for (int a=0; a<52; a++) for (int b=a+1; b<52; b++) {
            Integer t=map.get(key(a,b));
            TIER[a][b]=TIER[b][a]=t==null?9:t;
        }
    }
    private static int rank(int c) { return c%13+2; }
    private static String key(int a,int b) {
        int hi=Math.max(rank(a),rank(b)), lo=Math.min(rank(a),rank(b));
        return ""+RANK.charAt(hi)+RANK.charAt(lo)+(hi==lo?"":a/13==b/13?"s":"o");
    }
    private static String dec(double x) {
        long y=Math.round(x*10);
        return (y/10)+(y%10==0?"":"."+y%10);
    }
    private static String pct(double x) { return dec(x*100)+"%"; }
    private static int openTier(String pos,int seats) {
        if ("BTN".equals(pos) || "BTN/SB".equals(pos)) return 7;
        if ("CO".equals(pos) || "SB".equals(pos)) return 6;
        if ("HJ".equals(pos) || "LJ".equals(pos) || ("UTG".equals(pos)&&seats==6)) return 5;
        return 4;
    }

    private static int bit(int c) { return (1<<rank(c)) | (rank(c)==14 ? 2 : 0); }
    private static class Draw {
        int count;
        String text, explanation;
    }
    // Direct draws only. Count overlapping straight and flush cards just once.
    private static int drawCount(int a,int b,int[] board,int size,Draw output) {
        if (size!=3 && size!=4) return 0;
        int table=0, s1=a/13, s2=b/13, n1=1+(s1==s2?1:0), n2=1;
        for(int i=0;i<size;i++){
            int c=board[i]; table|=bit(c);
            if(c/13==s1) n1++;
            if(c/13==s2) n2++;
        }
        if(n1>=5 || n2>=5) return 0;
        int flush=n1==4?s1:n2==4?s2:-1;
        int face=table|bit(a)|bit(b), hits=0;
        for(int high=14;high>=5;high--){
            int mask=31<<(high-4), missing=mask&~face;
            if(missing==0) { hits=0; break; }
            if((missing&(missing-1))==0 && (mask&face&~table)!=0)
                hits|=(missing==2 ? 1<<14 : missing);
        }
        int tally=Integer.bitCount(hits);
        int count=4*tally+(flush>=0?9-tally:0);
        if(count==0 || output==null) return count;
        output.count=count;
        String kind=tally>0?(flush>=0?"顺子或同花":"顺子"):"同花";
        int left=50-size;
        String odds=pct((double)count/left);
        output.text=kind+"听牌 · "+count+" 张补牌 · 下一张 "+odds;
        StringBuilder sb=new StringBuilder();
        for(int i=2;i<=14;i++) if((hits&(1<<i))!=0){
            if(sb.length()>0) sb.append("、");
            sb.append(i==10?"10":String.valueOf(RANK.charAt(i)));
        }
        if(tally>0) sb.append(" 可成顺");
        if(flush>=0) sb.append(tally==0?"":"，").append("再来一张").append(SUIT[flush]).append("可成同花");
        sb.append("。按未知牌等可能估算，下一张命中率为 ").append(count).append(" ÷ ").append(left).append(" ≈ ").append(odds).append("。");
        if(size==3) {
            sb.append("若能看到河牌，两张内命中这些补牌的概率为 ").append(pct(1-(47-count)*(46-count)/(47.0*46))).append("。");
            if(count<=10) sb.append("四二法则粗估，看一张约 ").append(2*count).append("%，看两张约 ").append(4*count).append("%。");
        }
        output.explanation=sb.append("命中也可能输，没中也可能赢。").toString();
        return count;
    }

    private static final class Rival {
        int id, pre, post, stage;
        boolean large;
        String pos;
        double[] cum;
        Rival(int i,String p) {id=i;pos=p;}
        double prior(int t,int seats) {
            switch(pre){
                case 0:return 1;
                case 1:return t<=2?.15:t<=7?1:t==8?.6:.19;
                case 2:return t<=1?.16:t<=5?1:t<=7?("BB".equals(pos)?.92:.49):t==8?.17:.035;
                case 3:int end=openTier(pos,seats);return t<=end?1:t==end+1?.29:.018;
                case 4:return t<=1?1:t==2?.7:t==3?.19:t==4?.05:.005;
                default:return t==0?1:t==1?.68:t==2?.115:t==3?.023:.0017;
            }
        }
    }
    private final Game g;
    private final Game.Player hero;
    private final Game.Legal legal;
    private final Result r=new Result();
    private final Draw draw=new Draw();
    private final Random random;
    private final Rival[] rivals;
    private final int[] hidden, hole;
    private final int seats, n, bb, call;
    private final int[] poolSize, poolStart;
    private int raises, limpers, total, levels, combos;
    private int[] first,second;
    private boolean exact;
    private Coach(Game game) {
        g=game;
        hero=g.players[0]; hole=hero.cards;
        bb=g.bb; legal=g.legal(); call=legal.call;
        seats=g.players.length;
        Rival[] all=new Rival[seats];
        ArrayList<Rival> live=new ArrayList<>();
        long seed=321037;
        for(int c:hole) seed=seed*31+c;
        for(int c:g.board) seed=seed*31+c;
        for(int i=0;i<seats;i++){
            Game.Player p=g.players[i];
            seed=seed*31+p.total; seed=seed*31+(p.folded?1:0);
            all[i]=new Rival(i,p.pos);
            if(i>0 && !p.folded) live.add(all[i]);
        }
        random=new Random(seed*31+g.button);
        for(Game.Action a:g.history){
            Rival v=all[a.id];
            boolean raised="raise".equals(a.type)||"bet".equals(a.type);
            if(a.street==0){
                if(raised) {
                    raises++;
                    v.pre=raises==1?3:raises==2?4:5;
                    if(a.to>=10*bb && raises==1) v.pre=4;
                    if(a.to>=28*bb) v.pre=5;
                } else if("call".equals(a.type)) {
                    if(raises==0) limpers++;
                    v.pre=Math.max(v.pre,raises==0?1:raises==1?2:raises==2?4:5);
                }
            } else if(raised || "call".equals(a.type)){
                v.stage=a.street;
                v.post="call".equals(a.type)?1:"bet".equals(a.type)?2:3;
                v.large=a.paid>=a.pot*.85;
            }
        }
        rivals=live.toArray(new Rival[0]); n=rivals.length;
        boolean[] seen=new boolean[52];
        for(int c:hole) seen[c]=true;
        for(int c:g.board) seen[c]=true;
        hidden=new int[50-g.board.length];
        for(int i=0,k=0;i<52;i++) if(!seen[i]) hidden[k++]=i;
        poolSize=new int[seats]; poolStart=new int[seats];
        // A short stack cannot win the part above their contribution cap.
        int cap=hero.total+call, lower=0;
        while(lower<cap) {
            int top=cap;
            for(Rival v:rivals){
                Game.Player p=g.players[v.id];
                if(p.allin && p.total>lower && p.total<top) top=p.total;
            }
            int size=top-lower;
            for(int i=1;i<seats;i++) size+=Math.max(0,Math.min(g.players[i].total,top)-lower);
            poolSize[levels]=size; poolStart[levels++]=top;
            total+=size; lower=top;
        }
        r.threshold=call==0?0:(double)call/total;
        drawCount(hole[0],hole[1],g.board,g.board.length,draw);
        if(draw.count!=0) r.draw=draw.text;
    }

    private static int classify(int[] cards,int[] board,int count,int base,int high) {
        int a=cards[0], b=cards[1], cat=Game.category(Game.score(cards,2+count));
        if(cat>base && (cat>=3 || (cat==2 && base==0))) return 4;
        if((rank(a)==rank(b) && rank(a)>high) || rank(a)==high || rank(b)==high) return 3;
        if(cat>base) return 2;
        int out=drawCount(a,b,board,count,null);
        return out>=8?2:out>0?1:0;
    }
    private void prepare() {
        boolean need=exact;
        boolean[] stage=new boolean[4];
        for(Rival v:rivals) {
            if(v.pre!=0 || v.post!=0) need=true;
            if(v.post!=0) stage[v.stage]=true;
        }
        if(!need) return;
        combos=hidden.length*(hidden.length-1)/2;
        first=new int[combos]; second=new int[combos];
        int k=0;
        for(int i=0;i<hidden.length;i++) for(int j=i+1;j<hidden.length;j++) {
            first[k]=hidden[i];second[k]=hidden[j];k++;
        }
        int[][] classes=new int[4][];
        int[] cards=new int[7];
        System.arraycopy(g.board,0,cards,2,g.board.length);
        for(int s=1;s<=3;s++) if(stage[s]) {
            int size=s+2,base=Game.category(Game.score(g.board,size)),high=0;
            for(int j=0;j<size;j++) high=Math.max(high,rank(g.board[j]));
            classes[s]=new int[combos];
            for(int j=0;j<combos;j++) {
                cards[0]=first[j];cards[1]=second[j];
                classes[s][j]=classify(cards,g.board,size,base,high);
            }
        }
        for(Rival v:rivals){
            if(!exact && v.pre==0 && v.post==0) continue;
            double sum=0;
            v.cum=new double[combos];
            for(int j=0;j<combos;j++){
                double weight=v.prior(TIER[first[j]][second[j]],seats);
                if(v.post!=0){
                    int cls=classes[v.stage][j];
                    weight*=POST[v.post][cls];
                    if(v.large && cls<3) weight*=.58;
                }
                v.cum[j]=(sum+=weight);
            }
        }
    }
    private int pick(int[] used,int iter) {
        int c;
        do{c=hidden[random.nextInt(hidden.length)];}while(used[c]==iter);
        used[c]=iter;
        return c;
    }
    private void simulate() {
        exact=g.board.length==5 && n==1;
        prepare();
        int[] cards=new int[7];
        System.arraycopy(g.board,0,cards,2,g.board.length);
        cards[0]=hole[0]; cards[1]=hole[1];
        int known=g.board.length==5?Game.score(cards):-1;
        if(exact) {
            double sum=0, prev=0;
            for(int j=0;j<combos;j++){
                cards[0]=first[j];cards[1]=second[j];
                int rank=Game.score(cards);
                double weight=rivals[0].cum[j]-prev;
                sum+=weight*(known>rank?1:known==rank?.5:0);
                prev=rivals[0].cum[j];
            }
            r.equity=sum/prev;
            r.samples=combos;
            return;
        }
        r.samples=n<=2?1800:n<=4?1280:960;
        double wins=0;
        int[] used=new int[52], next=new int[n*2], scores=new int[n];
        for(int iter=1;iter<=r.samples;iter++) {
            int start=random.nextInt(n);
            for(int v=0;v<n;v++){
                int i=(start+v)%n, a=-1, b=-1;
                double[] cum=rivals[i].cum;
                if(cum!=null) for(int retry=0;retry<48;retry++) {
                    double dart=random.nextDouble()*cum[combos-1];
                    int left=0,right=combos-1;
                    while(left<right) {
                        int mid=(left+right)>>>1;
                        if(cum[mid]>dart) right=mid; else left=mid+1;
                    }
                    if(used[first[left]]!=iter && used[second[left]]!=iter){
                        a=first[left]; b=second[left]; used[a]=used[b]=iter;break;
                    }
                }
                if(a<0){a=pick(used,iter); b=pick(used,iter);}
                next[2*i]=a; next[2*i+1]=b;
            }
            for(int k=2+g.board.length;k<7;k++) cards[k]=pick(used,iter);
            cards[0]=hole[0];cards[1]=hole[1];
            int mine=known<0?Game.score(cards):known;
            for(int i=0;i<n;i++){
                cards[0]=next[2*i];cards[1]=next[2*i+1];
                scores[i]=Game.score(cards);
            }
            for(int t=0;t<levels;t++) {
                int split=1;
                for(int i=0;i<n;i++){
                    Game.Player p=g.players[rivals[i].id];
                    if(p.allin && p.total<poolStart[t]) continue;
                    if(scores[i]>mine) {split=0;break;}
                    if(scores[i]==mine) split++;
                }
                if(split!=0) wins+=(double)poolSize[t]/split;
            }
        }
        r.equity=wins/((double)r.samples*total);
    }

    private String amount(int chips) { return g.tournament?String.valueOf(chips):dec((double)chips/bb)+" BB"; }
    private void say(String action,String suggestion,String reason){
        r.action=action; r.suggestion="建议"+suggestion; r.reason=reason;
    }
    private void fold(String why){ say("fold","弃牌",why); }
    private void check(String why){ say("check","过牌",why); }
    private void match(String why){ say("call","跟注 "+amount(call),why); }
    private void raise(double target,String why){
        r.to=Math.max(legal.min,Math.min(legal.max,(int)Math.round(target)));
        String action=g.bet==0?"bet":"raise";
        String label=r.to==legal.max?"全下到 ":g.bet==0?"下注 ":"加注到 ";
        say(action,label+amount(r.to),why);
    }
    private void advise(){
        double eq=r.equity,gap=eq-r.threshold;
        boolean allIn=true,cover=false,behind=false;
        for(Rival v:rivals){
            Game.Player p=g.players[v.id];
            if(!p.allin) {
                allIn=false;
                if(p.stack+p.bet>g.bet) cover=true;
                if(p.bet<g.bet) behind=true;
            }
        }
        boolean finalBet=allIn || legal.max<=g.bet;
        boolean canRaise=legal.raise && cover;
        if(g.street==0) {
            int tier=TIER[hole[0]][hole[1]], limit=openTier(hero.pos,seats);
            String name=key(hole[0],hole[1]);
            boolean big="BB".equals(hero.pos), small="SB".equals(hero.pos);
            if(raises==0 && canRaise && legal.max>6*bb) {
                if(big) {
                    if(tier<=3 || (limpers==1 && tier<=4))
                        raise((3+limpers)*bb,"前面只有平跟，强牌适合加注争取价值。");
                    else check("你已下大盲，无需再补筹码就能看翻牌。");
                } else if(tier<=Math.max(3,limit-(limpers>0?1:0))){
                    if(limpers>0) raise((3+limpers)*bb,"已有对手平跟，主动加注能争取减少对手。");
                    else raise((small?3:2.5)*bb,hero.pos+" 位拿到 "+name+"，适合主动加注入池。");
                } else if(small && limpers>0 && tier<=7 && gap>.07)
                    match("补齐小盲成本低，但翻牌后你先行动，需谨慎。");
                else if(limpers>=2 && tier<=6 && (name.length()==2 || name.endsWith("s")) && gap>.035)
                    match("多人已入池，可以低成本看翻牌。");
                else fold(hero.pos+" 位的 "+name+" 偏弱，等待更好的机会。");
            } else if(call==0) check("不用再补筹码，先免费看翻牌。");
            else if(canRaise && (tier==0 || (tier==1 && raises<=1 && g.bet<=7*bb)))
                raise(Math.max(2.5*bb,g.bet*(raises>1?2.3:(big||small?3.6:3))),"强起手牌适合主动加注，争取减少对手。");
            else if(finalBet) {
                if(gap>=0) match("估算权益达到门槛，跟完无需再投入。");
                else fold("估算权益不足以承担这次跟注。");
            } else if(tier<=1 && gap>-.025) match("强牌能继续。面对较大加注，先控制底池。");
            else if(!big && tier>=6 && raises>0 && call>=2*bb) fold("面对加注，这手牌容易被同类强牌压制。");
            else if((raises>=2 || call>=8*bb) && tier>=4 && gap<.09) fold("面对较强的加注范围，不宜再投入太多。");
            else if(gap>=(big?.025:.045) && (tier<=5 || (big && tier<=8)))
                match(big?"大盲已投入，补齐成本不高。":"估算权益高于门槛，可先看翻牌。");
            else fold(gap<0?"估算权益低于跟注门槛。":"牌力偏弱，后面还可能有人加注。");
            return;
        }
        int[] mine=Arrays.copyOf(hole,2+g.board.length);
        System.arraycopy(g.board,0,mine,2,g.board.length);
        int cat=Game.category(Game.score(mine)),boardCat=Game.category(Game.score(g.board));
        boolean strong=cat>boardCat && cat>=2, river=g.street==3;
        finalBet=finalBet || (river && !behind);
        if(call==0) {
            if(canRaise && cat>boardCat && (eq>(n==1?.63:.53) || (strong && eq>.47 && n>=3)))
                raise(g.pot*(strong?.65:.5),"牌力较强，可以让较弱的牌付费继续。");
            else if(draw.count>0 && cat<=1) check("先控制投入，争取低成本等到补牌。");
            else check(river?"下注优势不明显，可过牌争取摊牌。":"无需跟注，先控制底池。");
        } else if(canRaise && eq>(strong?.72:.84) && cat>boardCat)
            raise(g.bet+(g.pot+call)*.62,"对手下注后你仍有较高权益，可以加注争取价值。");
        else if(gap<0) fold(draw.count>0?"虽然有补牌，估算权益仍低于跟注门槛。":"估算权益低于跟注门槛，继续不划算。");
        else if(!finalBet && gap<(river?.005:Math.min(.055,.018+.007*(n-1))))
            fold("只略高于门槛，后续还有下注风险。");
        else if(gap<.025) match("估算权益刚达门槛，优势很小。");
        else if(draw.count>0 && (double)draw.count/(50-g.board.length)<r.threshold)
            match("权益还包括其他赢法和平分底池，已高于跟注门槛。");
        else match(finalBet?"估算权益高于门槛，可以跟注看摊牌。":"估算权益高于门槛，后续再评估。");
    }

    private void explain(){
        ArrayList<String> parts=new ArrayList<>();
        if(g.street==0){
            String s=key(hole[0],hole[1]);
            String kind=s.length()==2?"口袋对子":s.endsWith("s")?"同花色":"不同花色";
            parts.add(hero.pos+" 位 · "+s+"（"+kind+"）。位置靠后通常能先看到更多人的行动，起手牌范围可适当放宽。");
        }
        if(draw.count>0) parts.add(draw.explanation);
        if(call>0) parts.add("跟注还需 "+amount(call)+"，跟完后可争夺 "+amount(total)+"。回本门槛为 "+
            dec((double)call/bb)+" ÷ "+dec((double)total/bb)+" ≈ "+pct(r.threshold)+"。"+
            (total<g.pot+call?"超出你筹码上限的部分不计入。":"")+
            (g.street<3 && legal.raise?"这里只算当前价格，后续可能还要投入。":""));
        else parts.add("过牌无需投入筹码，也不会放弃这手牌。若之后有人下注，你还有决策机会。");
        String estimate=exact?"遍历 "+r.samples+" 种对手底牌组合":"抽样模拟 "+r.samples+" 次";
        parts.add("假设你与场上 "+n+" 名对手都到摊牌，"+estimate+"。你平均分到可争夺底池的 "+pct(r.equity)+"，平局按份额计。");
        parts.add("对手底牌未知。按位置和公开行动估计对手范围，未行动者按随机手牌估计。权益未计入对手弃牌的收益，建议仅作练习参考。");
        r.details=parts.toArray(new String[0]);
    }

    public static Result analyze(Game g) {
        if(g==null || g.done || g.actor!=0 || g.players[0].cards.length!=2) return null;
        Coach model=new Coach(g);
        if(model.n==0 || model.total<=0) return null;
        model.simulate();
        model.advise();
        model.explain();
        return model.r;
    }
}
