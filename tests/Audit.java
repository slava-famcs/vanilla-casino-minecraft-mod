package casino;
import java.util.*;
import java.nio.file.*;
import org.bukkit.Material;

final class Audit {
    static void run(Rules rules) throws Exception {
        var lines=new ArrayList<String>();
        lines.add("game,resource,stake,games,wins,jackpots,expected_jackpots,base_return,expected_base,distribution,all_prizes");
        int n=500000;
        for(var d:Device.values()) for(var m:Rules.allowed) for(int size:new int[]{1,64}){
            double l=rules.profiles.get(m).luck();
            double jackpot=switch(d){case SLOT->.0004*l;case TABLE->.00015*l*6/13;case WHEEL->.001*l/8;};
            double expected=switch(d){case SLOT->.816+.0288*l;case TABLE->12./13*(1+.00075*l);case WHEEL->(6.7+.012*l)/8;};
            int[] bins=new int[d==Device.TABLE?13:d==Device.SLOT?5:8];
            int hits=0,j=0;
            long base=0;
            var prizes=new TreeMap<String,Long>();
            var bets=Map.of(13,(long)size);
            for(int i=0;i<n;i++){
                var r=rules.roll(d,m);
                var p=rules.pay(d,r,m,bets);
                bins[r.index()]++;
                if(p.tier()==3)j++;
                if(!p.items().isEmpty())hits++;
                for(var a:p.items())prizes.merge(a.type().name(),a.count(),Long::sum);
                if(!p.items().isEmpty() && p.items().getFirst().type()==m)base+=p.items().getFirst().count();
            }
            double ratio=base/(double)n/size;
            lines.add(String.join(",",d.id,m.name(),""+size,""+n,""+hits,""+j,""+(n*jackpot),""+ratio,""+expected,
                Arrays.toString(bins).replace(',',';'),prizes.toString().replace(',',';')));
            for(int i=0;i<bins.length;i++){
                double p=d!=Device.SLOT?1./bins.length:new double[]{.31,.049,.004*l,.0004*l,.641-.0044*l}[i];
                near(bins[i],n,p);
            }
            near(j,n,jackpot);
            Smoke.check(Math.abs(ratio-expected)<.025,"return "+ratio);
        }
        Files.write(Path.of("audit.csv"),lines);
    }
    static void near(int count,int n,double p){
        Smoke.check(Math.abs(count-n*p)<6*Math.sqrt(n*p*(1-p))+1,"distribution "+count+" vs "+n*p);
    }
}
