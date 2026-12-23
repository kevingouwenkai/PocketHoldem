import com.pocketpractice.holdem.*;
import java.util.*;
import org.json.*;

public class TournamentTest {
    static void check(boolean v){if(!v)throw new AssertionError();}
    static void verify(Game g){
        Game copy=Game.load(g.save());
        SessionTest.same(g,copy);
        check(copy.tournament && copy.bb==g.bb && copy.button==g.button && Arrays.equals(copy.ranks,g.ranks));
        int sum=g.done?0:g.pot;
        boolean[] used=new boolean[7];
        for(Game.Player p:g.players){
            sum+=p.stack;
            int r=g.ranks[p.id];
            if(r>0){check(!used[r]); used[r]=true;}
            check(p.stack>=0);
            if(g.done)check((r>1)==(p.stack==0));
            if(!g.done && r>1)check(p.folded && p.cards.length==0 && p.total==0);
        }
        check(sum==6000);
        for(int i=g.remaining()+1;i<=6;i++)check(used[i]);
        check(g.finished()==used[1]);
        if(!g.done)check(g.ranks[g.actor]==0);
    }
    public static void main(String[] args){
        int hands=0,early=0,pots=0,head=0,won=0;
        for(int run=0;run<100;run++){
            Game g=Game.tournament();
            for(Game.Player p:g.players)check(p.total+p.stack==1000);
            while(true){
                hands++;
                check(g.hand<200 && g.bb==(g.hand<=6?20:g.hand<=12?30:g.bb));
                verify(g);
                if(!g.done && g.remaining()==2){
                    head++;
                    check(g.history.get(0).id==g.button && g.actor==g.button);
                }
                while(!g.done){
                    if(g.actor>0)g.ai();
                    else{
                        Game.Legal l=g.legal();
                        if(run==0 || run==1){
                            Coach.Result r=Coach.analyze(g.view());
                            g.act(r.action,r.to);
                        }else if(run%3==0 && l.raise)g.act("raise",l.max);
                        else g.act(l.check?"check":run%3==1?"fold":"call");
                    }
                    verify(g);
                }
                if(g.pots.size()>1)pots++;
                if(g.finished())break;
                if(g.ranks[0]>1)early++;
                g=Game.load(g.save()).next();
            }
            if(g.ranks[0]==1)won++;
            for(Game.Player p:g.players)if(g.ranks[p.id]==1)check(p.stack==6000);
            try{g.next();throw new AssertionError();}catch(IllegalStateException expected){}
        }
        // Forced all-in with a known winner and two equal starting stacks.
        JSONObject data=new JSONObject(Game.tournament().save());
        data.put("hand",79).put("button",0).put("stacks",new JSONArray("[3000,1000,1000,500,500,0]"))
            .put("places",new JSONArray("[0,0,0,0,0,6]"));
        int[] deck=new int[52];
        for(int i=0;i<52;i++)deck[i]=i;
        // Player 0 gets two aces, low disconnected board with no flush.
        int[] top={0,1,2,3,12,13,14,15,16,25,4,18,32,46,5,35,7,49};
        for(int i=0;i<top.length;i++){
            int j=0;while(deck[j]!=top[i])j++;
            deck[j]=deck[51-i];deck[51-i]=top[i];
        }
        data.put("deck",new JSONArray(deck));
        Game g=Game.load(data.toString());
        while(!g.done)g.act(g.legal().check?"check":"call");
        verify(g);
        System.out.println("Forced finish "+Arrays.toString(g.ranks)+" "+g.log);
        check(Arrays.equals(g.ranks,new int[]{1,2,3,4,5,6}));
        check(early>0 && head>0 && pots>0);
        System.out.println("100 events, hands="+hands+" post-exit hands="+early+" side-pot hands="+pots+" HU="+head+" wins="+won);
    }
}
