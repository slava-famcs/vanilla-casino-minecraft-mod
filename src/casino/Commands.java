package casino;
import java.io.File;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

final class Commands implements TabExecutor {
    final Casino plugin;
    final Games g;
    final Ledger l;
    final List<String> admin=List.of("stats","give","reload","enable","disable","list","check","repair","rounds","pending");
    Commands(Casino plugin){this.plugin=plugin; g=plugin.games; l=g.ledger;}
    static String id(Machine m){return UUID.nameUUIDFromBytes(m.line().getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString().substring(0,12);}
    static boolean admin(CommandSender s){return s instanceof ConsoleCommandSender || s.hasPermission("vanillacasino.admin");}
    boolean enabled(Device d){return !l.state.disabled.contains(d.id);}
    Device device(String name){
        return Arrays.stream(Device.values()).filter(d->d.id.equals(name)).findFirst().orElseThrow(()->new IllegalArgumentException("Неизвестный тип"));
    }
    void stats(CommandSender s,String[] args){
        UUID who=s instanceof Player p?p.getUniqueId():null;
        String page="summary";
        for(int i=1;i<args.length;i++){
            String a=args[i];
            if(a.equals("items")||a.equals("history")){page=a;continue;}
            if(!admin(s))throw new IllegalArgumentException("Доступна только своя статистика");
            Player online=Bukkit.getPlayerExact(a);
            if(online!=null)who=online.getUniqueId();
            else try{who=UUID.fromString(a);}
            catch(IllegalArgumentException ex){
                who=l.state.stats.entrySet().stream().filter(e->a.equalsIgnoreCase(e.getValue().name))
                    .map(Map.Entry::getKey).findFirst().orElseThrow(()->new IllegalArgumentException("Укажите известный ник или UUID"));
            }
        }
        if(who==null)throw new IllegalArgumentException("/casino stats <игрок>");
        for(Round r:g.rounds.values())if(r.payouts.containsKey(who)&&r.tick<r.duration+3){
            s.sendMessage("Дождитесь окончания вращения.");return;
        }
        var stats=l.state.stats.getOrDefault(who,new Stats());
        stats.show(s,page);
    }
    String inspect(Machine m,boolean fix){
        if(m.world()==null)return "мир недоступен";
        if(!fix && !m.world().isChunkLoaded(m.x()>>4,m.z()>>4))return "чанк выгружен";
        if(fix && g.locked(m))return "занято";
        int missing=0,conflict=0;
        var blocks=m.cells();
        for(var b:blocks){
            if(b.getType()==Material.BARRIER)continue;
            if(!b.getType().isAir())conflict++;else missing++;
        }
        if(fix && conflict==0){
            for(var b:blocks)if(b.getType().isAir() && !m.world().getNearbyEntities(org.bukkit.util.BoundingBox.of(b),
                e->e instanceof org.bukkit.entity.LivingEntity).isEmpty())return "освободите место";
            for(var b:blocks)if(b.getType().isAir())b.setType(Material.BARRIER,false);
            plugin.hide(m);plugin.refresh();
            return "восстановлено блоков "+missing+" · "+inspect(m,false);
        }
        var scene=plugin.scenes.get(m);
        return "нет блоков "+missing+" · конфликтов "+conflict+" · модель "+(scene!=null&&scene.valid()?"OK":"нет");
    }
    @Override public boolean onCommand(CommandSender s,Command c,String alias,String[] a){
        try{
            if(a.length==0){s.sendMessage(admin(s)?"/casino "+String.join(" | ",admin):"/casino stats [items|history]");return true;}
            if(a[0].equals("stats")){stats(s,a);return true;}
            if(!admin(s)){s.sendMessage("Недостаточно прав");return true;}
            if(l.failed)throw new IllegalStateException("Ошибка журнала. Проверьте диск.");
            switch(a[0]){
                case "give" -> {
                    if(a.length!=3)throw new IllegalArgumentException("/casino give <игрок> <тип>");
                    Player p=Bukkit.getPlayerExact(a[1]);
                    Device d=device(a[2]);
                    if(p==null || !enabled(d))throw new IllegalArgumentException("Игрок не в сети или устройство выключено");
                    if(!p.getInventory().addItem(d.item()).isEmpty())s.sendMessage("Инвентарь заполнен");
                    else s.sendMessage("Выдано: "+d.title+" → "+p.getName());
                }
                case "reload" -> {
                    if(!g.rounds.isEmpty()||!l.state.bets.isEmpty())throw new IllegalStateException("Дождитесь расчётов и возврата открытых ставок");
                    var r=new Rules(new File(plugin.getDataFolder(),"settings.yml"));
                    g.rules=r;l.rules=r;
                    s.sendMessage("Настройки применены");
                }
                case "enable","disable" -> {
                    Device d=device(a[1]);
                    if(a[0].equals("disable")){
                        l.state.disabled.add(d.id);
                        for(var m:plugin.machines)if(m.device()==d)
                            for(var uid:List.copyOf(l.bets(m).keySet()))g.refund(m,uid);
                    }else l.state.disabled.remove(d.id);
                    l.save();s.sendMessage(d.title+(enabled(d)?" включено":" выключено"));
                }
                case "list","check","repair","rounds" -> {
                    if(a[0].equals("repair") && a.length!=2)throw new IllegalArgumentException("/casino repair <ID|all>");
                    int count=0;
                    for(var m:plugin.machines){
                        if(a.length>1&&!a[1].equals("all")&&!id(m).equals(a[1]))continue;
                        String detail=switch(a[0]){
                            case "list"->m.line()+(enabled(m.device())?"":" OFF");
                            case "repair"->inspect(m,true);
                            case "check"->inspect(m,false);
                            default->{
                                var r=g.rounds.get(m);
                                yield r!=null?"кадр "+r.tick+"/"+r.duration+" · участников "+r.payouts.size():
                                    "отсчёт "+g.countdown.getOrDefault(m,0)+" · ставки "+l.bets(m);
                            }
                        };
                        count++;s.sendMessage(id(m)+" · "+detail);
                    }
                    if(count==0)s.sendMessage("Нет устройств по запросу");
                }
                case "pending" -> {
                    s.sendMessage("Выплат "+l.state.due.size()+" · операций "+l.state.pending.size());
                    l.state.due.values().forEach(d->s.sendMessage(d.owner()+" · "+id(Machine.parse(d.site()))+" · "+
                        (l.spinning.contains(d.round())?"игра":d.prize().type()+" ×"+d.prize().count())));
                    l.state.pending.forEach((uid,t)->s.sendMessage(uid+" · "+t));
                }
                default -> s.sendMessage(String.join(" | ",admin));
            }
        }catch(IndexOutOfBoundsException ex){s.sendMessage("/casino give <игрок> <тип> · enable|disable <тип>");}
        catch(Exception ex){s.sendMessage("Ошибка: "+ex.getMessage());}
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender s,Command c,String alias,String[] a){
        List<String> options=new ArrayList<>();
        if(a.length==1)options.addAll(admin(s)?admin:List.of("stats"));
        else{
            if(a[0].equals("stats"))options.addAll(List.of("items","history"));
            if(admin(s)){
                if(a[0].equals("give")&&a.length==3||Set.of("enable","disable").contains(a[0]))for(Device d:Device.values())options.add(d.id);
                else if(a[0].equals("give")||a[0].equals("stats")) Bukkit.getOnlinePlayers().forEach(p->options.add(p.getName()));
                else if(a[0].equals("repair")||a[0].equals("check"))plugin.machines.forEach(m->options.add(id(m)));
            }
        }
        return StringUtil.copyPartialMatches(a[a.length-1],options,new ArrayList<>());
    }
}

