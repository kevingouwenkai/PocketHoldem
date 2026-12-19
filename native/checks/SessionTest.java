import com.pocketpractice.holdem.Game;
import com.pocketpractice.holdem.Coach;
import java.util.*;

public class SessionTest {
    static void ok(boolean v) { if(!v) throw new AssertionError(); }
    static void same(Game a, Game b) {
        ok(a.pot==b.pot && a.actor==b.actor && a.hand==b.hand && a.street==b.street);
        ok(Arrays.equals(a.board,b.board) && Arrays.equals(a.payouts,b.payouts));
        for(int i=0; i<a.players.length; i++) {
            Game.Player p=a.players[i], q=b.players[i];
            ok(Arrays.equals(p.cards,q.cards) && p.stack==q.stack && p.total==q.total);
            ok(p.folded==q.folded && p.allin==q.allin);
        }
    }
    public static void main(String[] args) {
        int turns=0, snapshots=0;
        for (int n:new int[]{6,9}) {
            Game g=Game.create(n);
            for(int i=0;i<100;i++) {
                do{
                    Game b=Game.load(g.save());
                    same(g,b);
                    snapshots++;
                    g=b;
                    if(g.actor==0){
                        Game v=g.view(0);
                        for(int k=1;k<n;k++)ok(v.players[k].cards==null||v.players[k].cards.length==0);
                        Coach.Result hint=Coach.analyze(v);
                        ok(hint!=null&&hint.equity>=0&&hint.equity<=1.000001);
                        ok(hint.threshold>=0&&hint.threshold<=1);
                        ok(hint.details.length>0);
                        turns++;
                        if(i%3==0)g.act(g.legal().check?"check":"call");
                        else g.act(hint.action,hint.to);
                    }else g.ai();
                }while(!g.done);
                same(g, Game.load(g.save()));
                g.next();
            }
        }
        System.out.println("Passed state restore and coaching: "+snapshots+" snapshots, "+turns+" player decisions");
    }
}
