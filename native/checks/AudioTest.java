import com.pocketpractice.holdem.*;
import java.util.*;
public class AudioTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    static Game.Action last(Game g){return g.history.get(g.history.size()-1);}
    static void hero(Game g,Narrator.Cue c){
        check(c!=null && c.priority);
        Game.Legal l=g.legal();
        check(c.line.contains("到你了，"));
        check(c.line.endsWith(l.check?"可以过牌":"跟"+Narrator.amount(g,l.call)));
    }
    public static void main(String[] args){
        Game g=Game.tournament();
        check(Narrator.current(g,true).line.contains("比赛开始"));
        check(Narrator.amount(g,1050).equals("一千零五十"));
        g.act("call");
        g.act("raise",80);
        check(Narrator.move(g,last(g)).equals("阿川加到八十"));
        g.act("fold");g.act("fold");g.act("fold");
        Narrator.Before before=new Narrator.Before(g);
        g.act("fold");
        check(before.after(g,false,2).line.equals("到你了，跟六十"));
        check(Narrator.current(Game.load(g.save()),false).line.equals("到你了，跟六十"));
        check(new Narrator.Before(g).after(g,false,0)==null);
        g.act("call");
        check(Narrator.move(g,last(g)).equals("你跟了六十"));
        Game b=Game.create(9);
        check(Narrator.amount(b,1).equals("半个大盲"));
        check(Narrator.amount(b,5).equals("二点五个大盲"));
        int turns=0,awards=0,skips=0,up=0,exits=0;
        for(int run=0;run<30;run++){
            g=Game.tournament();
            while(!g.finished()){
                before=new Narrator.Before(g);
                boolean skip=false;
                int old=g.bb,place=g.ranks[0];
                if(g.done)g.next();
                else if(g.actor==0)g.act(g.legal().check?"check":run%2==0?"call":"fold");
                else if(run%4==0){
                    skip=true;skips++;
                    while(!g.done && g.actor>0)g.ai();
                }else g.ai();
                Narrator.Cue cue=before.after(g,skip,2);
                check(cue!=null);
                if(g.actor==0){
                    hero(g,cue);hero(g,Narrator.current(Game.load(g.save()),false));turns++;
                }
                if(old!=g.bb&&!g.done){check(cue.line.contains("升盲"));up++;}
                if(g.done){
                    check(cue.fx==Narrator.Fx.AWARD && cue.priority);awards++;
                    if(g.ranks[0]>1&&place==0){check(cue.line.contains("第"+Narrator.num(g.ranks[0])+"名"));exits++;}
                }else if(g.actor!=0&&!cue.priority)check(cue.line.isEmpty());
            }
            check(Narrator.rank(g).contains(g.ranks[0]==1?"冠军":"第"+Narrator.num(g.ranks[0])+"名"));
        }
        System.out.println("Audio checks OK: turns="+turns+" awards="+awards+" skips="+skips+" levels="+up+" exits="+exits);
    }
}
