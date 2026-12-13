package casino;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import net.kyori.adventure.text.Component;
import static net.kyori.adventure.text.format.NamedTextColor.*;

final class Stats {
    String name="";
    long total,wins,jackpots,ticks;
    Map<String,Long> plays=new TreeMap<>(),spent=new TreeMap<>(),earned=new TreeMap<>(),
        picked=new TreeMap<>(),highest=new TreeMap<>(),largest=new TreeMap<>();
    List<String> history=new ArrayList<>();

    void record(Device d,Ledger.Bet b,Round r,Rules.Pay pay){
        total++;
        ticks+=r.duration+3;
        plays.merge(d.id,1L,Long::sum);
        String key=b.type().name();
        spent.merge(key,b.total(),Long::sum);
        highest.merge(key,b.total(),Math::max);
        if(!pay.items().isEmpty())wins++;
        if(pay.tier()==3)jackpots++;
        var one=new TreeMap<String,Long>();
        for(var a:pay.items()) one.merge(a.type().name(),a.count(),Long::sum);
        one.forEach((k,v)->{earned.merge(k,v,Long::sum);largest.merge(k,v,Math::max);});
        String result=r.to.title(d);
        history.addFirst(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM HH:mm"))+
            " · "+d.title+" · "+b.total()+" "+Games.name(b.type())+" · "+result+
            (pay.tier()==3?" ★ ":" → ")+(one.isEmpty()?"проигрыш":describe(one)));
        if(history.size()>10)history.removeLast();
    }
    static String describe(Map<String,Long> values){
        var s=new StringJoiner(", ");
        values.forEach((k,n)->s.add(Games.name(Material.valueOf(k))+" ×"+n));
        return s.toString();
    }
    void show(CommandSender out,String page){
        out.sendMessage(Component.text("◆ Казино  /  "+name+"  /  "+page,GOLD));
        switch(page){
            case "history" -> history.forEach(s->out.sendMessage(Component.text(s,GRAY)));
            case "items" -> {
                out.sendMessage(Component.text("Начислено · подобрано · рекорд за раунд",YELLOW));
                var keys=new TreeSet<>(earned.keySet());
                keys.addAll(picked.keySet());
                for(String k:keys)out.sendMessage(Component.translatable(Material.valueOf(k).translationKey())
                    .append(Component.text("   "+earned.getOrDefault(k,0L)+" · "+picked.getOrDefault(k,0L)+" · "+largest.getOrDefault(k,0L),AQUA)));
            }
            default -> {
                out.sendMessage("Игр "+total+" · выигрышей "+wins+" · проигрышей "+(total-wins)+
                    String.format(Locale.ROOT," · %.1f%%",total==0?0:100.*wins/total));
                out.sendMessage("Джекпоты "+jackpots+" · время игр "+String.format("%d:%02d:%02d",ticks/72000,ticks/1200%60,ticks/20%60));
                for(var d:Device.values())out.sendMessage(d.title+" · "+plays.getOrDefault(d.id,0L));
                out.sendMessage(Component.text("Ставки / начислено / итог / макс. ставка / выигрыш",YELLOW));
                for(var m:Rules.allowed){
                    String k=m.name();
                    long a=spent.getOrDefault(k,0L),b=earned.getOrDefault(k,0L);
                    out.sendMessage(Games.name(m)+"   "+a+" / "+b+" / "+(b>a?"+":"")+(b-a)+" / "+highest.getOrDefault(k,0L)+" / "+largest.getOrDefault(k,0L));
                }
                out.sendMessage(Component.text("/casino stats items  ·  /casino stats history",GRAY));
            }
        }
        if(total==0)out.sendMessage("Пока нет сыгранных раундов.");
    }
}
