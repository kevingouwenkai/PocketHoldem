import com.pocketpractice.holdem.Game;
import java.util.Arrays;
import java.util.Random;
class GameTest {
    static int sum(int[] a){int s=0;for(int x:a)s+=x;return s;}
    static void check(boolean ok){if (!ok)throw new AssertionError();}
    static void finish(Game g){while(!g.done)g.act(g.legal().check?"check":"call");}
    public static void main(String[] args) throws Exception {
        int[] counts=new int[9];
        for(int a=0;a<48;a++) for(int b=a+1;b<49;b++) for(int c=b+1;c<50;c++)
          for(int d=c+1;d<51;d++)for(int e=d+1;e<52;e++)
            counts[Game.category(Game.score(new int[]{a,b,c,d,e}))]++;
        check(Arrays.equals(counts,new int[]{1302540,1098240,123552,54912,10200,5108,3744,624,40}));
        Random rand=new Random(1000);
        int actions=0,sides=0,splits=0,returns=0;
        for(int n:new int[]{6,9}) {
            Game g=Game.create(n);
            for (int iter=0;iter<4000;iter++) {
                if(iter>0) {
                    for (Game.Player p:g.players) p.stack=1+rand.nextInt(iter%3==0?4:400);
                    g.next();
                }
                int initial=g.pot,k=0;
                for(Game.Player p:g.players)initial+=p.stack;
                while(!g.done){
                    check(++k<300);
                    check(!g.players[g.actor].folded && g.players[g.actor].stack>0);
                    if(iter<10)for(Game.Player p:g.view().players)check(p.id==0?p.cards.length==2:p.cards.length==0);
                    Game.Legal l=g.legal();
                    double r=rand.nextDouble();
                    if(iter<1000 && g.actor!=0)g.ai();
                    else if(l.raise && r<.38)g.act("raise",rand.nextBoolean()?l.max:l.min+rand.nextInt(1+l.max-l.min));
                    else g.act(l.check?"check":r<.60?"fold":"call");
                    actions++;
                }
                int after=0;
                for(Game.Player p:g.players) {after+=p.stack;check(p.stack>=0);if(p.folded)check(g.payouts[p.id]==0);}
                check(initial==after);
                check(sum(g.payouts)==g.pot);
                if(g.pots.size()>1)sides++;
                if(sum(g.refunds)>0)returns++;
                for(Game.Pot pot:g.pots)if(pot.winners.length>1)splits++;
            }
        }
        for(int cap:new int[]{17,18}) {
            Game g=Game.create(6);
            g.players[1].stack=13; g.players[3].stack=cap;
            g.act("raise",10).act("raise",13).act("call").act("raise",cap).act("fold").act("fold");
            check(g.actor==0);check(g.legal().raise==(cap==18)); check(g.legal().min==cap+8);
            g.act("call");check(g.actor==2 && !g.legal().raise);finish(g);
        }
        System.out.println("Passed all five-card categories and 8000 hands. actions="+actions+" sides="+sides+" splits="+splits+" refunds="+returns);
    }
}
