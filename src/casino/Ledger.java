package casino;

import com.google.gson.Gson;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

/** Main thread only. Physical drops are disposable projections of durable obligations. */
final class Ledger implements Listener {
    static final NamespacedKey RECEIPT=new NamespacedKey("casino","last_transfer");
    static final NamespacedKey DROP=new NamespacedKey("casino","delivery");
    record Bet(Material type,Map<Integer,Long> picks){
        long total(){return picks.values().stream().mapToLong(Long::longValue).reduce(0L,Math::addExact);}
    }
    record Due(UUID owner,String site,Rules.Prize prize,UUID round){}
    // A positive quantity is a claim, a negative quantity is a deposit.
    record Transfer(UUID token,String site,Material type,int pick,int quantity,UUID due){}
    static final class State {
        Map<String,Map<UUID,Bet>> bets=new LinkedHashMap<>();
        Map<UUID,Due> due=new LinkedHashMap<>();
        Map<UUID,Transfer> pending=new LinkedHashMap<>();
        Map<UUID,Stats> stats=new LinkedHashMap<>();
        Set<String> disabled=new HashSet<>();
        Map<String,Rules.Result> faces=new HashMap<>();
    }
    final State state;
    final Path file;
    final Gson json=new Gson();
    Rules rules;
    final Casino plugin;
    final Set<UUID> spinning=new HashSet<>();
    final Map<UUID,Item> live=new HashMap<>();
    final Map<UUID,Integer> ages=new HashMap<>();
    boolean failed;
    Ledger(Casino plugin, Rules rules) throws IOException {
        this.plugin=plugin;
        this.rules=rules;
        file=plugin.getDataFolder().toPath().resolve("ledger.json");
        state=Files.exists(file)?Objects.requireNonNull(json.fromJson(Files.readString(file),State.class)):new State();
        // Locked rounds already have final prizes. Unlocked bets are always refundable.
        for(var row:state.bets.entrySet()) row.getValue().forEach((id,bet)->credit(id,row.getKey(),new Rules.Prize(bet.type,bet.total(),0,0),null));
        state.bets.clear();
        save();
    }
    static void replace(Path tmp,Path dest) throws IOException {
        for(int i=0;;i++){
            try{
                Files.move(tmp,dest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                return;
            }catch(AccessDeniedException locked){
                // A concurrent Windows reader can briefly block replacement.
                if(i==4)throw locked;
                java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
            }
        }
    }
    void save(){
        try{
            var tmp=file.resolveSibling("ledger.tmp");
            Files.writeString(tmp,json.toJson(state));
            try(var channel=FileChannel.open(tmp,StandardOpenOption.WRITE)){channel.force(true);}
            replace(tmp,file);
        } catch(Exception ex){
            failed=true;
            throw new IllegalStateException("Casino ledger unavailable. Stop and inspect storage.",ex);
        }
    }
    Map<UUID,Bet> bets(Machine m){return state.bets.getOrDefault(m.line(),Map.of());}
    void credit(UUID player,String site,Rules.Prize prize,UUID round){
        state.due.put(UUID.randomUUID(),new Due(player,site,prize,round));
    }
    void refund(Machine m,UUID player){
        var row=state.bets.get(m.line());
        if(row==null) return;
        var bet=row.remove(player);
        if(bet==null) return;
        if(row.isEmpty()) state.bets.remove(m.line());
        credit(player,m.line(),new Rules.Prize(bet.type,bet.total(),0,0),null);
        save();
    }
    void deposit(Player player,Machine m,int pick,ItemStack held,int n){
        state.stats.computeIfAbsent(player.getUniqueId(),k->new Stats()).name=player.getName();
        var tx=new Transfer(UUID.randomUUID(),m.line(),held.getType(),pick,-n,null);
        transfer(player,tx,()->{
            var left=held.clone();
            left.subtract(n);
            player.getInventory().setItemInMainHand(left);
        });
    }
    private void transfer(Player p,Transfer tx,Runnable change){
        UUID id=p.getUniqueId();
        if(failed || state.pending.putIfAbsent(id,tx)!=null) throw new IllegalStateException("Unresolved inventory transfer");
        save();
        // The marker and inventory are serialized together in player.dat.
        try{
            change.run();
            p.getPersistentDataContainer().set(RECEIPT,PersistentDataType.STRING,tx.token.toString());
            p.saveData();
            finish(id,tx,true,false);
        }catch(RuntimeException ex){failed=true;throw ex;}
    }
    void reconcile(Player p){
        UUID id=p.getUniqueId();
        Transfer tx=state.pending.get(id);
        if(tx!=null && !failed) finish(id,tx,tx.token.toString().equals(p.getPersistentDataContainer().get(RECEIPT,PersistentDataType.STRING)),true);
    }
    private void finish(UUID id,Transfer tx,boolean committed,boolean recovery){
        if(committed){
            if(tx.quantity<0){
                if(recovery) credit(id,tx.site,new Rules.Prize(tx.type,-tx.quantity,0,0),null);
                else state.bets.computeIfAbsent(tx.site,k->new LinkedHashMap<>())
                    .computeIfAbsent(id,k->new Bet(tx.type,new TreeMap<>())).picks.merge(tx.pick,-(long)tx.quantity,Math::addExact);
            }else{
                Due old=state.due.remove(tx.due);
                var a=old.prize;
                if(old.round!=null)state.stats.computeIfAbsent(id,k->new Stats()).picked.merge(a.type().name(),(long)tx.quantity,Long::sum);
                long left=a.count()-tx.quantity;
                if(left>0) state.due.put(tx.due,new Due(old.owner,old.site,
                    new Rules.Prize(a.type(),left,a.efficiency(),a.unbreaking()),old.round));
            }
        }
        state.pending.remove(id);
        save();
    }
    void redirect(UUID owner,Machine m){
        state.due.replaceAll((id,d)->{
            if(!d.owner.equals(owner)||spinning.contains(d.round)) return d;
            clear(id);
            return new Due(owner,m.line(),d.prize,d.round);
        });
        save();
    }
    void clear(UUID id){
        var item=live.remove(id);
        if(item!=null) item.remove();
        ages.remove(id);
    }
    void close(){ for(var id:List.copyOf(live.keySet())) clear(id); }
    static ItemStack stack(Rules.Prize prize){
        var stack=ItemStack.of(prize.type(),(int)Math.min(prize.count(),prize.type().getMaxStackSize()));
        if(prize.efficiency()>0){
            stack.addEnchantment(Enchantment.EFFICIENCY,prize.efficiency());
            stack.addEnchantment(Enchantment.UNBREAKING,prize.unbreaking());
        }
        return stack;
    }
    static int room(Player p,ItemStack item){
        int n=0;
        for(var slot:p.getInventory().getStorageContents()){
            if(slot==null || slot.getType().isAir()) n+=item.getMaxStackSize();
            else if(slot.isSimilar(item)) n+=Math.max(0,item.getMaxStackSize()-slot.getAmount());
        }
        return n;
    }
    Item spawn(Machine m,Player p,Due d){
        var loc=m.origin().add(0,m.device()==Device.TABLE?1.12:.45,0);
        Vector out=m.front().getDirection();
        if(m.device()!=Device.TABLE) loc.add(out.clone().multiply(.62));
        else loc.add(out.clone().multiply(1.25));
        if(!loc.getBlock().isPassable()) loc=p.getLocation().add(0,.35,0);
        return p.getWorld().dropItem(loc,stack(d.prize),item->{
            item.setPersistent(false);
            item.setCanPlayerPickup(false);
            item.setCanMobPickup(false);
            item.setUnlimitedLifetime(true);
            item.setInvulnerable(true);
            item.setVelocity(out.multiply(.11).setY(.12));
            item.getPersistentDataContainer().set(DROP,PersistentDataType.BYTE,(byte)1);
        });
    }
    void tick(int clock){
        int interval=rules.num("delivery.interval");
        if(failed || clock%interval!=0) return;
        Set<UUID> served=new HashSet<>();
        for(UUID id:List.copyOf(state.due.keySet())){
            Due d=state.due.get(id);
            if(spinning.contains(d.round) || state.pending.values().stream().anyMatch(t->id.equals(t.due))) continue;
            Player owner=Bukkit.getPlayer(d.owner);
            Machine m=Machine.parse(d.site);
            if(owner==null || owner.isDead() || owner.getWorld()!=m.world() ||
                owner.getLocation().distanceSquared(m.origin())>Math.pow(rules.num("delivery.radius"),2)){
                clear(id);
                continue;
            }
            if(!served.add(d.owner)){clear(id);continue;}
            var item=live.get(id);
            int age=ages.merge(id,interval,Integer::sum);
            if(item==null || !item.isValid() || item.getWorld()!=m.world() || item.getLocation().distanceSquared(m.origin())>36 ||
                    age%rules.num("delivery.recall")<interval){
                if(item!=null) item.remove();
                live.put(id,spawn(m,owner,d));
                continue;
            }
            if(age<10) continue;
            List<Player> candidates=new ArrayList<>(item.getWorld().getNearbyPlayers(item.getLocation(),1.35));
            candidates.sort(Comparator.comparing(p->!p.equals(owner)));
            for(Player p:candidates) if(collect(id,owner,p,age)) break;
        }
    }
    boolean collect(UUID id,Player owner,Player p,int age){
        Due d=state.due.get(id);
        if(d==null || !live.containsKey(id) || failed || !owner.getUniqueId().equals(d.owner)) return false;
        if(p.isDead() || p.getGameMode()==GameMode.SPECTATOR || p.getGameMode()==GameMode.ADVENTURE)return false;
        var sample=stack(d.prize);
        if(!p.getUniqueId().equals(d.owner) && (age<rules.num("delivery.private-ticks") || room(owner,sample)==0))return false;
        int n=Math.min(sample.getAmount(),room(p,sample));
        if(n==0)return false;
        sample.setAmount(n);
        var tx=new Transfer(UUID.randomUUID(),d.site,sample.getType(),0,n,id);
        transfer(p,tx,()->{
            if(!p.getInventory().addItem(sample).isEmpty()) throw new IllegalStateException("Inventory changed during pickup");
        });
        clear(id);
        if(rules.cfg.getBoolean("effects.sounds"))
            p.playSound(p.getLocation(),Sound.ENTITY_ITEM_PICKUP,.55f*(float)rules.rate("effects.volume"),1.3f);
        return true;
    }
    static boolean marked(Item item){return item.getPersistentDataContainer().has(DROP);}
    @EventHandler public void merge(ItemMergeEvent e){if(marked(e.getEntity())||marked(e.getTarget()))e.setCancelled(true);}
    @EventHandler public void pickup(EntityPickupItemEvent e){if(marked(e.getItem()))e.setCancelled(true);}
    @EventHandler public void hopper(InventoryPickupItemEvent e){if(marked(e.getItem()))e.setCancelled(true);}
}




