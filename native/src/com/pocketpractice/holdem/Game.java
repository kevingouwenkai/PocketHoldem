package com.pocketpractice.holdem;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

/** Offline no-limit Hold'em. One practice chip is half a BB. */
public final class Game {
    private static final String[] LABEL = {"高牌","一对","两对","三条","顺子","同花","葫芦","四条","同花顺"};
    private static final String[] SIX = {"BTN","SB","BB","UTG","HJ","CO"};
    private static final String[] NINE = {"BTN","SB","BB","UTG","UTG+1","MP","LJ","HJ","CO"};
    private static final String[] NAMES = {"你","阿川","可可","小满","一舟","阿宁","小北","安然","陈默"};
    private static final String[] STYLES = {"","紧凶","松弱","紧弱","松凶","紧凶","松弱","松凶","紧弱"};
    private static final String[] STREETS = {"翻牌前","翻牌","转牌","河牌"};
    private static final Random RANDOM = new Random();

    public static final class Player {
        public int id,stack,bet,total,actedAt=-1;
        public String name,style,pos,last="";
        public boolean allin,folded;
        public int[] cards = new int[0];
    }
    public static final class Legal {
        public boolean check,fold,raise;
        public int call,min,max;
    }
    public static final class Action {
        public final int id,street,to,paid,pot;
        public final String type;
        Action(int id,int street,String type,int to,int paid,int pot) {
            this.id=id; this.street=street; this.type=type;
            this.to=to; this.paid=paid; this.pot=pot;
        }
    }
    public static final class Pot {
        public final int amount;
        public final int[] eligible,winners;
        Pot(int amount,int[] eligible,int[] winners) {
            this.amount=amount; this.eligible=eligible; this.winners=winners;
        }
    }

    public int bb=2,sb=1,buyin=200;
    public boolean tournament;
    public int[] ranks;
    private int[] openingRanks;
    private static final int[] BLINDS={20,30,50,80,120,200,300,500,800,1200,2000,3000,6000,12000};
    public int level(){return Math.min(BLINDS.length,1+(hand-1)/6);}
    public int remaining(){
        int count=0;
        for(int rank:ranks) if(rank<=1) count++;
        return count;
    }
    public boolean finished(){return tournament && remaining()==1;}
    public static Game tournament(){
        Game g=new Game(6);
        g.tournament=true;
        g.buyin=1000;
        for(Player p:g.players)p.stack=g.buyin;
        return g.next();
    }
    private int liveSeat(int from,int step){
        for(int i=0;i<players.length;i++){
            from=(from+step+players.length)%players.length;
            if(ranks[from]==0)return from;
        }
        throw new IllegalStateException("无可用座位");
    }
    // Higher opening stack takes precedence. Equal stacks use clockwise order left of BTN.
    private void classify(){
        int place=remaining();
        ArrayList<Integer> out=new ArrayList<>();
        for(int i=1;i<=6;i++){
            int id=(button+i)%6;
            if(openingStacks[id]>0 && players[id].stack==0)out.add(id);
        }
        out.sort((a,b)->Integer.compare(openingStacks[b],openingStacks[a]));
        place-=out.size();
        for(int id:out){
            ranks[id]=++place;
            log.add(players[id].name+" 出局 · 第 "+place+" 名");
        }
        if(remaining()==1)for(Player p:players)if(p.stack>0)ranks[p.id]=1;
    }
    public int hand,button,street,actor=-1,bet,minRaise,pot;
    public boolean done=true,showdown;
    public Player[] players;
    public int[] board,payouts,refunds;
    public final ArrayList<Action> history = new ArrayList<>();
    public final ArrayList<String> log = new ArrayList<>();
    public final ArrayList<Pot> pots = new ArrayList<>();
    private int[] deck,openingStacks;
    private int cursor;

    private static int high(int mask) { return 31-Integer.numberOfLeadingZeros(mask); }
    private static int top(int mask,int count) {
        int result=0;
        for (int i=0; i<count; i++) {
            int rank=mask==0 ? 0 : high(mask);
            result=(result<<4)|rank;
            mask &= ~(1<<rank);
        }
        return result;
    }
    private static int straight(int mask) {
        mask |= (mask>>13)&2; // Ace also plays low.
        int run=mask & (mask<<1) & (mask<<2) & (mask<<3) & (mask<<4);
        return run==0 ? 0 : high(run);
    }
    public static int category(int value) { return value>>>20; }
    public static int score(int[] cards) { return score(cards,cards.length); }
    public static int score(int[] cards,int length) {
        int ranks=0,pairs=0,trips=0,quads=0,s=0,h=0,d=0,c=0;
        for (int i=0; i<length; i++) {
            int id=cards[i],m=1<<(id%13+2);
            quads|=trips&m; trips|=pairs&m; pairs|=ranks&m; ranks|=m;
            if (id<13) s|=m;
            else if (id<26) h|=m;
            else if (id<39) d|=m;
            else c|=m;
        }
        int f=Integer.bitCount(s)>=5?s:Integer.bitCount(h)>=5?h:Integer.bitCount(d)>=5?d:Integer.bitCount(c)>=5?c:0;
        if (f!=0) {
            int run=straight(f);
            if (run!=0) return (8<<20)|(run<<16);
        }
        if (quads!=0) return (7<<20)|(high(quads)<<16)|(top(ranks^quads,1)<<12);
        int tr=high(trips);
        if (trips!=0 && (pairs^(1<<tr))!=0)
            return (6<<20)|(tr<<16)|(high(pairs^(1<<tr))<<12);
        if (f!=0) return (5<<20)|top(f,5);
        int run=straight(ranks);
        if (run!=0) return (4<<20)|(run<<16);
        if (trips!=0) return (3<<20)|(tr<<16)|(top(ranks^(1<<tr),2)<<8);
        if (pairs!=0) {
            int a=high(pairs),rest=pairs^(1<<a);
            if (rest!=0) {
                int b=high(rest);
                return (2<<20)|(a<<16)|(b<<12)|(top(ranks^(1<<a)^(1<<b),1)<<8);
            }
            return (1<<20)|(a<<16)|(top(ranks^pairs,3)<<4);
        }
        return top(ranks,5);
    }
    public static int[] join(int[] hole,int[] board) {
        int[] both=Arrays.copyOf(hole,hole.length+board.length);
        System.arraycopy(board,0,both,hole.length,board.length);
        return both;
    }
    public static int score(int[] hole,int[] board) { return score(join(hole,board)); }
    public static String name(int[] cards) { return name(score(cards)); }
    public static String name(int[] hole,int[] board) { return name(score(hole,board)); }
    public static String name(int value) {
        return value==((8<<20)|(14<<16)) ? "皇家同花顺" : LABEL[category(value)];
    }
    private static int[] shuffle() {
        int[] deck=new int[52];
        for (int i=0; i<deck.length; i++) {
            int j=RANDOM.nextInt(i+1);
            deck[i]=deck[j]; deck[j]=i;
        }
        return deck;
    }
    private Game(int n) {
        if (n!=6 && n!=9) throw new IllegalArgumentException("请选择六人桌或九人桌");
        players=new Player[n]; ranks=new int[n];
        button=n-4;
        for (int i=0;i<n;i++) {
            Player p=new Player();
            p.id=i; p.name=NAMES[i]; p.style=STYLES[i]; p.stack=buyin;
            players[i]=p;
        }
    }
    public static Game create(int n) { return new Game(n).next(); }
    public Game next() {
        if (!done) throw new IllegalStateException("本手还未结束");
        if(finished())throw new IllegalStateException("比赛已结束");
        int dealer=(button+1)%players.length;
        if(tournament && hand>0){
            int big=liveSeat(history.get(1).id,1);
            dealer=liveSeat(big,-1);
            if(remaining()>2)dealer=liveSeat(dealer,-1);
        }
        return start(shuffle(),dealer);
    }
    private Game start(int[] shuffled,int dealer) {
        int n=players.length;
        hand++; button=dealer; street=0; board=new int[0]; deck=shuffled;
        if(tournament){bb=BLINDS[level()-1];sb=bb/2;}
        openingRanks=ranks.clone();
        cursor=deck.length; bet=bb; minRaise=bb; pot=0; actor=-1; done=false; showdown=false;
        history.clear(); log.clear(); pots.clear();
        payouts=new int[n]; refunds=new int[n]; openingStacks=new int[n];
        int count=remaining(),id=button;
        int[] seats=new int[count];
        for(Player p:players){
            openingStacks[p.id]=p.stack;
            p.folded=ranks[p.id]>0;
            p.cards=new int[p.folded?0:2];
            p.bet=p.total=0; p.allin=false; p.last=""; p.actedAt=-1;
            p.pos=p.folded?"出局":"";
            if (!tournament && p.stack==0) {
                p.stack=buyin;
                log.add(p.name+" 补充 "+amount(buyin));
            }
        }
        for(int i=0;i<count;i++){
            seats[i]=id;
            players[id].pos=count==2?(i==0?"BTN/SB":"BB"):
                (n==9?NINE:SIX)[i<3?i:i+n-count];
            id=liveSeat(id,1);
        }
        for(int i=0;i<count*2;i++)players[seats[(i+1)%count]].cards[i/count]=deck[--cursor];
        post(players[seats[count==2?0:1]],sb,"sb");
        int big=seats[count==2?1:2];
        post(players[big],bb,"bb");
        advance(big);
        return this;
    }
    private String amount(int chips) { return tournament?String.valueOf(chips):chips/2+(chips%2==0?"":".5")+" BB"; }
    private void commit(Player p,int paid) {
        p.stack-=paid; p.total+=paid; p.bet+=paid; pot+=paid; p.allin=p.stack==0;
    }
    private void record(Player p,String type,int paid,String label) {
        p.last=label.replace("全下跟注 ","全下 ").replace("跟注 ","跟 ");
        log.add(p.name+" "+label);
        history.add(new Action(p.id,street,type,p.bet,paid,pot-paid));
    }
    private void post(Player p,int blind,String type) {
        int paid=Math.min(blind,p.stack);
        commit(p,paid);
        record(p,type,paid,("sb".equals(type)?"小盲 ":"大盲 ")+amount(paid));
    }
    public Legal legal() {
        Legal l=new Legal();
        if (done || actor<0) return l;
        Player p=players[actor];
        l.max=p.bet+p.stack;
        l.min=Math.min(l.max,bet+minRaise);
        l.call=Math.min(p.stack,Math.max(0,bet-p.bet));
        l.check=l.call==0; l.fold=l.call>0;
        // Multiple short all-ins together may reopen the action.
        if (l.max>bet && (p.actedAt<0 || bet-p.actedAt>=minRaise)) {
            for (Player q:players) if (q!=p && !q.folded && q.stack>0) { l.raise=true; break; }
        }
        return l;
    }
    public Game act(String type) { return act(type,0); }
    public Game act(String type,int to) {
        if (done || actor<0 || deck==null) throw new IllegalStateException("当前无法行动");
        Legal l=legal();
        Player p=players[actor];
        if ("bet".equals(type)) {
            if (bet>0) throw new IllegalArgumentException("已有下注");
            type="raise";
        }
        String label;
        int paid=0;
        if ("fold".equals(type) && l.fold) {
            p.folded=true; label="弃牌";
        } else if ("check".equals(type) && l.check) {
            label="过牌";
        } else if ("call".equals(type) && l.call>0) {
            paid=l.call; commit(p,paid);
            label=(p.allin?"全下跟注 ":"跟注 ")+amount(paid);
        } else if ("raise".equals(type) && l.raise && to>=l.min && to<=l.max) {
            paid=to-p.bet;
            int inc=to-bet;
            type=bet==0?"bet":"raise";
            minRaise=Math.max(minRaise,inc);
            commit(p,paid);
            bet=to;
            label=(p.allin?"全下 ":"bet".equals(type)?"下注 ":"加到 ")+amount(to);
        } else throw new IllegalArgumentException("此操作或金额不合法");
        p.actedAt=bet;
        record(p,type,paid,label);
        advance(p.id);
        return this;
    }
    private void refund() {
        Player leader=null;
        int first=0,second=0;
        for (Player p:players) {
            if (p.bet>first) {leader=p; second=first; first=p.bet;}
            else if (p.bet>second) second=p.bet;
        }
        if (leader==null || first<=second) return;
        int back=first-second;
        leader.stack+=back; leader.bet-=back; leader.total-=back; leader.allin=false;
        pot-=back; bet=second;
        refunds[leader.id]+=back;
        log.add("退还 "+leader.name+" "+amount(back));
    }
    private void advance(int after) {
        int n=players.length;
        for (;;) {
            int live=0,active=0,last=-1,highest=0;
            for (Player p:players) {
                highest=Math.max(highest,p.bet);
                if (!p.folded) {
                    live++;
                    if (p.stack>0) {active++; last=p.id;}
                }
            }
            if (live==1) {refund(); settle(false); return;}
            if (active==1) {
                bet=highest;
                if (players[last].bet<bet) {actor=last; return;}
            } else if (active>1) {
                for (int i=1; i<=n; i++) {
                    Player p=players[(after+i)%n];
                    if (!p.folded && p.stack>0 && (p.actedAt<0 || p.bet<bet)) {
                        actor=p.id; return;
                    }
                }
            }
            refund();
            if (street==3) {settle(true); return;}
            street++; cursor--; // Burn a card.
            int size=board.length;
            board=Arrays.copyOf(board,size+(street==1?3:1));
            for (int i=size;i<board.length;i++) board[i]=deck[--cursor];
            log.add("— "+STREETS[street]+" —");
            for (Player p:players) {
                p.bet=0; p.actedAt=-1;
                if (!p.folded && !p.allin) p.last="";
            }
            bet=0; minRaise=bb; after=button;
        }
    }
    private void settle(boolean reveal) {
        done=true; actor=-1; showdown=reveal;
        int n=players.length;
        if (!showdown) {
            for (Player p:players) if (!p.folded) {
                payouts[p.id]=pot;
                pots.add(new Pot(pot,new int[]{p.id},new int[]{p.id}));
            }
        } else {
            int[] scores=new int[n];
            for (Player p:players) if (!p.folded) scores[p.id]=score(p.cards,board);
            // Dead chips count toward a pot but cannot introduce an odd-chip
            // boundary. Only a live player's all-in changes eligibility.
            int prev=0;
            for (;;) {
                int cut=Integer.MAX_VALUE;
                for (Player p:players) if (!p.folded && p.total>prev) cut=Math.min(cut,p.total);
                if (cut==Integer.MAX_VALUE) break;
                int size=0,best=-1,ne=0,nw=0;
                int[] eligible=new int[n],winners=new int[n];
                for (Player p:players) {
                    size+=Math.max(0,Math.min(cut,p.total)-prev);
                    if (!p.folded && p.total>=cut) {
                        eligible[ne++]=p.id;
                        best=Math.max(best,scores[p.id]);
                    }
                }
                for (int i=1; i<=n; i++) {
                    Player p=players[(button+i)%n];
                    if (!p.folded && p.total>=cut && scores[p.id]==best) winners[nw++]=p.id;
                }
                for (int i=0; i<nw; i++) payouts[winners[i]]+=size/nw+(i<size%nw?1:0);
                pots.add(new Pot(size,Arrays.copyOf(eligible,ne),Arrays.copyOf(winners,nw)));
                prev=cut;
            }
        }
        for (Player p:players) {
            int won=payouts[p.id];
            p.stack+=won;
            if (won>0) log.add(p.name+" 赢得 "+amount(won));
        }
        if(tournament)classify();
    }

    /** Independent public snapshot, with no future cards or unrevealed opponents. */
    public Game view() { return view(0); }
    public Game view(int id) {
        Game v=new Game(players.length);
        v.tournament=tournament; v.ranks=ranks.clone(); v.bb=bb; v.sb=sb; v.buyin=buyin;
        v.hand=hand; v.button=button; v.street=street; v.actor=actor;
        v.bet=bet; v.minRaise=minRaise; v.pot=pot; v.done=done; v.showdown=showdown;
        v.board=board.clone(); v.payouts=payouts.clone(); v.refunds=refunds.clone();
        v.history.addAll(history); v.log.addAll(log);
        for (Pot pp:pots) v.pots.add(new Pot(pp.amount,pp.eligible.clone(),pp.winners.clone()));
        for (Player p:players) {
            Player q=v.players[p.id];
            q.name=p.name; q.style=p.style; q.pos=p.pos; q.last=p.last;
            q.bet=p.bet; q.total=p.total; q.stack=p.stack; q.actedAt=p.actedAt;
            q.folded=p.folded; q.allin=p.allin;
            if (p.id==id || (showdown && !p.folded)) q.cards=p.cards.clone();
        }
        return v;
    }

    private static double strength(int[] cards) {
        int x=cards[0]%13+2,y=cards[1]%13+2,hi=Math.max(x,y),lo=Math.min(x,y);
        if (hi==lo) return Math.min(.998,.585+(hi-2)*.037);
        boolean suited=cards[0]/13==cards[1]/13;
        int gap=hi-lo;
        return .215+(hi-2)*.032+(lo-2)*.019+(suited?.072:0)+
            (gap==1?.033:gap==2?.014:0)+(hi==14 && lo<=5?.024:0);
    }
    private static double rollout(int[] cards,int[] board,int count) {
        int[] pool=new int[52], all=Arrays.copyOf(board,7);
        boolean[] known=new boolean[52];
        for (int c:cards) known[c]=true;
        for (int c:board) known[c]=true;
        int length=0;
        for (int c=0;c<52;c++) if (!known[c]) pool[length++]=c;
        int samples=88,need=5-board.length+2*count;
        double result=0;
        for (int iter=0;iter<samples;iter++) {
            for (int k=0;k<need;k++) {
                int j=k+RANDOM.nextInt(length-k),tmp=pool[k];
                pool[k]=pool[j]; pool[j]=tmp;
            }
            int idx=0;
            for (int k=board.length;k<5;k++) all[k]=pool[idx++];
            all[5]=cards[0]; all[6]=cards[1];
            int mine=score(all),split=1;
            for (int i=0;i<count;i++) {
                all[5]=pool[idx++]; all[6]=pool[idx++];
                int other=score(all);
                if (other>mine) {split=0; break;}
                if (other==mine) split++;
            }
            if (split>0) result+=1.0/split;
        }
        return result/samples;
    }
    // Negative is fold, zero is check/call, positive is a raise-to amount.
    private int decision() {
        Legal l=legal();
        Player p=players[actor];
        boolean loose=p.style.startsWith("松"),aggressive=p.style.endsWith("凶");
        int pressure=0,limps=0,rivals=0,eligible=0;
        for (Action a:history) {
            if (a.street==street && ("raise".equals(a.type) || "bet".equals(a.type))) pressure++;
            if ("call".equals(a.type)) limps++;
        }
        for (Player q:players) {
            if (!q.folded && q.id!=actor) rivals++;
            eligible+=Math.min(q.total,p.total+l.call);
        }
        double price=l.call/(double)Math.max(1,eligible+l.call);
        if (street==0) {
            double value=strength(p.cards);
            boolean late="BTN".equals(p.pos) || "BTN/SB".equals(p.pos) || "CO".equals(p.pos);
            double position=late?.044:"BB".equals(p.pos)?.05:"SB".equals(p.pos)?.02:p.pos.startsWith("UTG")?-.03:0;
            double threshold=.697-(loose?.075:0)-position+Math.min(.24,Math.log(1.+(double)l.call/bb)/Math.log(2)*.065-.065);
            double amend=(RANDOM.nextDouble()-.5)*.115;
            if (l.call>0 && value<.98 && value+amend<threshold && !(value>.77 && price<.21)) return -1;
            double chance=pressure==0?(aggressive?.8:.29):value>.83?(aggressive?.65:.38):(aggressive?.11:.025);
            if (pressure>1 && value<.92) chance*=.17;
            if (l.raise && RANDOM.nextDouble()<chance) {
                double target=pressure==0?(2.5+limps+RANDOM.nextDouble())*bb:bet*(2.35+RANDOM.nextDouble()*.75);
                return Math.max(l.min,Math.min(l.max,(int)Math.round(target)));
            }
            return 0;
        }
        double equity=rollout(p.cards,board,rivals);
        double adjusted=equity-(bet>0?.044:0)-Math.min(.12,pressure*.036)+(loose?.035:-.015);
        boolean draw=street<3 && equity>.18 && equity<.44;
        double bluff=(aggressive?.14:.035)*(draw?1.35:1)/rivals;
        boolean strong=equity>Math.max(.44,1./(rivals+1)+.135)+(pressure>0?.11:0);
        boolean valueBet=strong && RANDOM.nextDouble()<(aggressive?.83:.54)/Math.max(1,pressure+.45);
        if (l.raise && (valueBet || (pressure<2 && RANDOM.nextDouble()<bluff))) {
            double size=(eligible+l.call)*(.33+RANDOM.nextDouble()*.48);
            return Math.max(l.min,Math.min(l.max,bet+(int)Math.round(size)));
        }
        if (l.check || adjusted>=price || (loose && RANDOM.nextDouble()<.07)) return 0;
        return -1;
    }
    public Game ai() {
        if (done || actor<=0) return this;
        int move=view(actor).decision();
        if (move>0) return act("raise",move);
        return act(move<0?"fold":legal().check?"check":"call");
    }

    // Replaying the fixed deck and already-taken actions preserves an exact
    // in-progress hand without having to serialize duplicate derived fields.
    public String save() {
        if (deck==null) throw new IllegalStateException("不可保存观察视图");
        try {
            JSONArray stacks=new JSONArray(),order=new JSONArray(),moves=new JSONArray();
            for (int stack:openingStacks) stacks.put(stack);
            for (int card:deck) order.put(card);
            for (int i=2; i<history.size(); i++) {
                Action a=history.get(i);
                moves.put(a.type).put(a.to);
            }
            JSONArray places=new JSONArray();
            for(int rank:openingRanks)places.put(rank);
            return new JSONObject().put("v",1).put("tournament",tournament).put("places",places).put("hand",hand).put("button",button)
                .put("stacks",stacks).put("deck",order).put("moves",moves).toString();
        } catch (JSONException ex) { throw new IllegalStateException(ex); }
    }
    public static Game load(String input) {
        try {
            JSONObject data=new JSONObject(input);
            JSONArray stacks=data.getJSONArray("stacks"),order=data.getJSONArray("deck"),moves=data.getJSONArray("moves");
            int n=stacks.length();
            Game g=new Game(n);
            int button=data.getInt("button"),number=data.getInt("hand");
            if (data.getInt("v")!=1 || button<0 || button>=n || number<1 || order.length()!=52 || moves.length()%2!=0)
                throw new IllegalArgumentException("无效的牌局");
            g.hand=number-1;
            int[] deck=new int[52];
            boolean[] seen=new boolean[52];
            for (int i=0;i<52;i++) {
                int card=order.getInt(i);
                if (card<0 || card>51 || seen[card]) throw new IllegalArgumentException("无效牌堆");
                seen[card]=true; deck[i]=card;
            }
            for (int i=0;i<n;i++) {
                int stack=stacks.getInt(i);
                if (stack<0) throw new IllegalArgumentException("无效筹码");
                g.players[i].stack=stack;
            }
            if(data.optBoolean("tournament",false)){
                g.tournament=true; g.buyin=1000;
                JSONArray places=data.getJSONArray("places");
                int total=0;
                boolean[] used=new boolean[7];
                for(Player p:g.players){
                    int rank=places.getInt(p.id);
                    if(rank<0 || rank>6 || rank==1 || (rank>0 && used[rank]) ||
                       (rank==0)!=(p.stack>0) || p.stack>6000)throw new IllegalArgumentException();
                    used[rank]=true; g.ranks[p.id]=rank; total+=p.stack;
                }
                if(n!=6 || total!=6000 || g.remaining()<2 || g.ranks[button]!=0)throw new IllegalArgumentException();
                for(int i=g.remaining()+1;i<=6;i++)if(!used[i])throw new IllegalArgumentException();
            }
            g.start(deck,button);
            for (int i=0;i<moves.length();i+=2) g.act(moves.getString(i),moves.getInt(i+1));
            return g;
        } catch (JSONException ex) { throw new IllegalArgumentException("无法读取牌局",ex); }
    }
}
