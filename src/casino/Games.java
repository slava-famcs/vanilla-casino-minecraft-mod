package casino;

import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import static net.kyori.adventure.text.Component.text;

final class Games implements Listener {
    final Casino plugin;
    Rules rules;
    final Ledger ledger;
    final Map<Machine,Round> rounds=new HashMap<>();
    final Map<Machine,Integer> countdown=new HashMap<>();
    final Map<UUID,Integer> lastDeposit=new HashMap<>();
    int clock;
    Games(Casino plugin, Rules rules,Ledger ledger){
        this.plugin=plugin;this.rules=rules;this.ledger=ledger;
    }
    static String name(Material m){
        return switch(m){
            case IRON_INGOT -> "железо";
            case GOLD_INGOT -> "золото";
            case EMERALD -> "изумруд";
            case DIAMOND -> "алмаз";
            case NETHERITE_INGOT -> "незерит";
            default -> m.name();
        };
    }
    static String summary(Ledger.Bet b){return b==null?"Нет ставки":name(b.type())+" × "+b.total();}
    boolean locked(Machine m){return rounds.containsKey(m) || !ledger.bets(m).isEmpty() || ledger.failed;}
    void refund(Machine m,UUID player){
        ledger.refund(m,player);
        if(ledger.bets(m).isEmpty()) countdown.remove(m);
    }
    boolean nearby(Player p,Machine m){
        return !p.isDead() && p.getWorld()==m.world() && p.getLocation().distanceSquared(m.origin())<=64;
    }
    void click(Player player,Machine m,String zone){
        var id=player.getUniqueId();
        if(ledger.failed){player.sendActionBar(text("Устройства временно недоступны"));return;}
        var hand=player.getInventory().getItemInMainHand();
        var bet=ledger.bets(m).get(id);
        if(player.isSneaking() && hand.getType().isAir()){
            if(bet!=null){
                refund(m,id);
                player.sendActionBar(text("Ставка возвращена · "+summary(bet)));
            }else{
                ledger.redirect(id,m);
                player.sendActionBar(text("Невыданные предметы можно забрать здесь"));
            }
            return;
        }
        if(ledger.state.disabled.contains(m.device().id)){player.sendActionBar(text("Устройство отключено"));return;}
        if(rounds.containsKey(m)){player.sendActionBar(text("Идёт игра"));return;}
        if(m.cells().stream().anyMatch(cell->cell.getType()!=Material.BARRIER)){
            player.sendActionBar(text("Нужен ремонт устройства"));return;
        }
        if(m.device()==Device.TABLE){
            new Board(m,player).open();
            return;
        }
        if(bet==null && !ledger.bets(m).isEmpty()){
            player.sendActionBar(text("Устройство занято"));
            return;
        }
        if(zone.equals("intake") && !hand.getType().isAir()){
            deposit(player,m,0,player.isSneaking());
            return;
        }
        boolean trigger=m.device()==Device.SLOT?zone.equals("lever"):zone.equals("button")||zone.equals("dial");
        if(trigger && bet!=null){start(m);return;}
        if(zone.equals("light") || zone.equals("reels")){
            player.sendActionBar(text("Пара ×"+rules.factors[0]+" · Тройка ×"+rules.factors[1]+" · Изумруды ×"+rules.factors[2]+" + приз · Алмазы — джекпот"));
            return;
        }
        if(zone.equals("pointer")){
            player.sendActionBar(text("1 → ×"+rules.num("wheel.refund")+" · 2 → ×"+rules.num("wheel.double")+" · 3 → ×"+rules.num("wheel.triple")+" · ? — шанс джекпота"));
            return;
        }
        if(bet!=null) player.sendActionBar(text(summary(bet)+" · Shift + ПКМ пустой рукой — возврат"));
        else if(zone.equals("intake")) player.sendActionBar(text("ПКМ с ресурсом · Shift — весь стак"));
        else player.sendActionBar(text(m.device()==Device.SLOT?
            "Ставка в прорезь · пара и тройка платят · три алмаза — джекпот":
            "Ставка на красный щиток · 0 — проигрыш, ↔ — обмен, ★ — приз, ? — сюрприз"));
    }
    void deposit(Player p,Machine m,int pick,boolean all){
        if(ledger.failed || ledger.state.disabled.contains(m.device().id) || rounds.containsKey(m)) return;
        if(lastDeposit.getOrDefault(p.getUniqueId(),clock-1)==clock)return;
        var held=p.getInventory().getItemInMainHand();
        var type=held.getType();
        if(!rules.profiles.containsKey(type) || !held.isSimilar(ItemStack.of(type))){
            p.sendActionBar(text("В основной руке нужен обычный ресурс: "+
                String.join(", ",rules.profiles.keySet().stream().map(Games::name).toList())));
            return;
        }
        var bet=ledger.bets(m).get(p.getUniqueId());
        if(bet!=null && type!=bet.type()){
            p.sendActionBar(text("Один ресурс на игру · "+summary(bet)));
            return;
        }
        if(bet==null && m.device()!=Device.TABLE && !ledger.bets(m).isEmpty()) return;
        ledger.deposit(p,m,pick,held,all?held.getAmount():1);
        lastDeposit.put(p.getUniqueId(),clock);
        Round.sound(m,rules,Sound.BLOCK_BARREL_OPEN,.45f,1.4f);
        p.sendActionBar(text(summary(ledger.bets(m).get(p.getUniqueId()))+" · Shift + ПКМ пустой рукой — возврат"));
    }
    void warn(Machine m,UUID id){
        if(!ledger.bets(m).containsKey(id) || countdown.containsKey(m) || rounds.containsKey(m)) return;
        int time=rules.num("roulette.warning");
        countdown.put(m,time);
        announce(m,time);
    }
    void announce(Machine m,int time){
        for(Player p:m.world().getNearbyPlayers(m.origin(),8))
            p.sendActionBar(text("Рулетка · ставки закроются через "+((time+19)/20)+" с"));
        Round.sound(m,rules,Sound.BLOCK_NOTE_BLOCK_BELL,.6f,1.1f);
    }
    void start(Machine m){
        var bets=ledger.bets(m);
        if(ledger.failed || ledger.state.disabled.contains(m.device().id) || bets.isEmpty() || rounds.containsKey(m)) return;
        var outcome=rules.roll(m.device(),bets.values().iterator().next().type());
        var r=new Round(m.device(),ledger.state.faces.get(m.line()),outcome,rules);
        for(var e:bets.entrySet()){
            var pay=rules.pay(m.device(),outcome,e.getValue().type(),e.getValue().picks());
            r.payouts.put(e.getKey(),pay);
            r.tier=Math.max(r.tier,pay.tier());
        }
        r.payouts.forEach((id,pay)->pay.items().forEach(item->ledger.credit(id,m.line(),item,r.id)));
        bets.forEach((id,bet)->ledger.state.stats.computeIfAbsent(id,k->new Stats()).record(m.device(),bet,r,r.payouts.get(id)));
        ledger.state.bets.remove(m.line());
        ledger.state.faces.put(m.line(),outcome);
        ledger.save();
        ledger.spinning.add(r.id);
        rounds.put(m,r);
        countdown.remove(m);
        if(m.device()==Device.TABLE)
            for(var p:Bukkit.getOnlinePlayers()) if(p.getOpenInventory().getTopInventory().getHolder() instanceof Board b && b.m.equals(m))p.closeInventory();
    }
    void report(Machine m,Round r){
        ledger.spinning.remove(r.id);
        r.payouts.forEach((id,pay)->{
            Player p=Bukkit.getPlayer(id);
            if(p==null) return;
            String title=r.to.title(m.device());
            if(m.device()==Device.WHEEL && Set.of(0,1,7).contains(r.to.index()))
                title="×"+rules.num("wheel."+Rules.wheel.get(r.to.index()));
            Component msg=text(title+switch(pay.tier()){
                case 0 -> " · без выигрыша";
                case 3 -> " · ДЖЕКПОТ!";
                default -> " ·";
            });
            for(var item:pay.items()) msg=msg.append(text(" "+item.count()+" × ")).append(Component.translatable(item.type().translationKey()));
            p.sendActionBar(msg);
        });
    }
    void tick(){
        if(ledger.failed) return;
        clock++;
        lastDeposit.clear();
        if(clock%20==0){
            for(var m:plugin.machines) for(var id:List.copyOf(ledger.bets(m).keySet())){
                Player p=Bukkit.getPlayer(id);
                if(p==null || !nearby(p,m)){refund(m,id);continue;}
                if(!countdown.containsKey(m) && !p.getOpenInventory().getTopInventory().getType().equals(InventoryType.CHEST))p.sendActionBar(text(summary(ledger.bets(m).get(id))+" · Shift + ПКМ пустой рукой — возврат"));
            }
        }
        for(Machine m:List.copyOf(countdown.keySet())){
            int time=countdown.get(m)-1;
            if(time==0) start(m);
            else{
                countdown.put(m,time);
                if(time%20==0 && m.world()!=null) announce(m,time);
            }
        }
        var it=rounds.entrySet().iterator();
        while(it.hasNext()){
            var entry=it.next();
            Machine m=entry.getKey();
            Round r=entry.getValue();
            Scene scene=plugin.scenes.get(m);
            r.tick++;
            int after=r.tick-r.duration-3;
            if(after==0) report(m,r);
            if(scene!=null && scene.valid()){
                if(r.tick<=r.duration && (r.tick%2==0 || r.tick==r.duration || m.device()==Device.TABLE))scene.draw(r);
                r.effects(m,rules,scene);
            }
            int extra=r.tier==3?rules.num("effects.celebration"):r.tier==2?Math.max(11,rules.num("effects.flash")):r.tier==1?rules.num("effects.flash"):0;
            if(after>=extra){
                if(scene!=null) scene.light(false);
                it.remove();
            }
        }
        ledger.tick(clock);
    }
    @EventHandler public void quit(PlayerQuitEvent e){
        if(ledger.failed)return;
        for(var m:plugin.machines) refund(m,e.getPlayer().getUniqueId());
    }
    @EventHandler public void join(PlayerJoinEvent e){
        Player p=e.getPlayer();
        ledger.reconcile(p);
        if(ledger.state.due.values().stream().anyMatch(d->d.owner().equals(p.getUniqueId())))
            p.sendMessage(text("Остались предметы казино. Подойдите к устройству или Shift + ПКМ пустой рукой по любому автомату."));
    }

    final class Board implements InventoryHolder {
        final Machine m;
        final Player p;
        final Inventory inv;
        Board(Machine m,Player p){
            this.m=m;this.p=p;
            inv=Bukkit.createInventory(this,27,text("Рулетка · ставки"));
        }
        public Inventory getInventory(){return inv;}
        void open(){render();p.openInventory(inv);}
        void put(int slot,Material mat,String title,String... lines){
            var item=ItemStack.of(mat);
            item.editMeta(meta->{
                meta.itemName(text(title));
                meta.lore(Arrays.stream(lines).map(Component::text).toList());
            });
            inv.setItem(slot,item);
        }
        void render(){
            Ledger.Bet b=ledger.bets(m).get(p.getUniqueId());
            for(int i=0;i<19;i++){
                String label=i<13?String.valueOf(i):Rules.groups[i-13];
                Material mat=i==0?Material.LIME_CONCRETE:i<13?i%2==1?Material.RED_CONCRETE:Material.BLACK_CONCRETE:
                    i==13?Material.RED_WOOL:i==14?Material.BLACK_WOOL:Material.OAK_SIGN;
                long amount=b==null?0:b.picks().getOrDefault(i,0L);
                put(i,mat,label+"  ×"+rules.num(i<13?"roulette.exact":"roulette.group")+(amount>0?"  • "+amount:""),
                    "Клик — 1 из основной руки","Shift + клик — весь стак","Красные — нечётные, чёрные — чётные","0 выигрывает только на числе 0");
            }
            put(20,Material.BARREL,summary(b),"Ставьте на одну или несколько клеток","Каждая ставка расходует предметы","Возможен дополнительный приз");
            put(22,Material.ARROW,"Вернуть все ставки","Предметы выпадут у стола");
            put(25,Material.LEVER,countdown.containsKey(m)?"Идёт отсчёт":"Начать раунд","Общий результат для всего стола");
        }
    }
    @EventHandler public void menu(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof Board b)) return;
        e.setCancelled(true);
        if(ledger.state.disabled.contains(b.m.device().id) || !Set.of(ClickType.LEFT,ClickType.RIGHT,ClickType.SHIFT_LEFT,ClickType.SHIFT_RIGHT).contains(e.getClick()))return;
        if((b.p.getGameMode()!=GameMode.SURVIVAL && b.p.getGameMode()!=GameMode.CREATIVE) || e.getWhoClicked()!=b.p || ledger.failed || !plugin.machines.contains(b.m) || rounds.containsKey(b.m)
                || !nearby(b.p,b.m) || !(e.isLeftClick()||e.isRightClick())) return;
        int slot=e.getRawSlot();
        if(slot>=0 && slot<19)deposit(b.p,b.m,slot,e.isShiftClick());
        else if(slot==22) refund(b.m,b.p.getUniqueId());
        else if(slot==25){
            if(!ledger.bets(b.m).containsKey(b.p.getUniqueId())){b.p.sendActionBar(text("Сначала сделайте ставку"));return;}
            warn(b.m,b.p.getUniqueId());
            Bukkit.getScheduler().runTask(plugin,()->{if(b.p.getOpenInventory().getTopInventory()==b.inv)b.p.closeInventory();});
        }
        b.render();
    }
    @EventHandler public void drag(InventoryDragEvent e){
        if(e.getView().getTopInventory().getHolder() instanceof Board)e.setCancelled(true);
    }
}




