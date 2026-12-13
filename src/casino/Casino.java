package casino;

import com.google.gson.JsonParser;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.joml.Vector3f;

public class Casino extends JavaPlugin implements Listener {
    final Set<Machine> machines=new LinkedHashSet<>();
    final Map<Machine,Scene> scenes=new HashMap<>();
    final Map<Device,Map<String,Vector3f>> parts=new EnumMap<>(Device.class);
    final List<NamespacedKey> recipes=new ArrayList<>();
    private Path file;
    Games games;

    @Override public void onEnable(){
        file=getDataFolder().toPath().resolve("machines.txt");
        try {
            Files.createDirectories(file.getParent());
            if(!new File(getDataFolder(),"settings.yml").exists()) saveResource("settings.yml",false);
            Rules rules=new Rules(new File(getDataFolder(),"settings.yml"));
            games=new Games(this,rules,new Ledger(this,rules));
            if(Files.exists(file))
                for(String row:Files.readAllLines(file)) if(!row.isBlank()) machines.add(Machine.parse(row));
            for(Device d:Device.values()){
                Map<String,Vector3f> pivots=new LinkedHashMap<>();
                try(var in=new InputStreamReader(Objects.requireNonNull(getResource("pivots/"+d.model+".json")))){
                    JsonParser.parseReader(in).getAsJsonObject().entrySet().forEach(e->{
                        var a=e.getValue().getAsJsonArray();
                        pivots.put(e.getKey(),new Vector3f(a.get(0).getAsFloat(),a.get(1).getAsFloat(),a.get(2).getAsFloat()));
                    });
                }
                if(d==Device.TABLE) pivots.put("ball",new Vector3f(8,9.65f,8));
                parts.put(d,pivots);
                if(!Bukkit.addRecipe(d.recipe())) throw new IllegalStateException("Recipe conflict: "+d.key());
                recipes.add(d.key());
            }
        } catch(Exception failure){
            throw new IllegalStateException("Cannot initialize Vanilla Casino",failure);
        }
        getCommand("casino").setExecutor(new Commands(this));
        Bukkit.getPluginManager().registerEvents(this,this);
        Bukkit.getPluginManager().registerEvents(games,this);
        Bukkit.getPluginManager().registerEvents(games.ledger,this);
        Bukkit.getOnlinePlayers().forEach(p->{games.ledger.reconcile(p);p.discoverRecipes(recipes);});
        Bukkit.getScheduler().runTaskTimer(this,this::refresh,1,20);
        Bukkit.getScheduler().runTaskTimer(this,games::tick,1,1);
        getLogger().info("Registered "+recipes.size()+" recipes, loaded "+machines.size()+" devices");
    }
    @Override public void onDisable(){
        if(games!=null)games.ledger.close();
        scenes.values().forEach(Scene::remove);
        scenes.clear();
        recipes.forEach(k->Bukkit.removeRecipe(k));
    }
    private boolean save(){
        try {
            Path tmp=file.resolveSibling("machines.tmp");
            Files.write(tmp,machines.stream().map(Machine::line).toList());
            Ledger.replace(tmp,file);
            return true;
        } catch(IOException ex){
            getLogger().log(java.util.logging.Level.SEVERE,"Could not save devices",ex);
            return false;
        }
    }
    void hide(Machine m){
        var old=scenes.remove(m);
        if(old!=null) old.remove();
    }
    void refresh(){
        for(var m:machines){
            World w=m.world();
            if(w==null || !w.isChunkLoaded(m.x()>>4,m.z()>>4)){
                hide(m);
                continue;
            }
            var scene=scenes.get(m);
            if(scene==null || !scene.valid()){
                hide(m);
                scenes.put(m,new Scene(m,parts.get(m.device()),games.ledger.state.faces.get(m.line())));
            }
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void unload(ChunkUnloadEvent e){
        for(Machine m:machines)
            if(m.worldId().equals(e.getWorld().getUID()) && m.x()>>4==e.getChunk().getX() && m.z()>>4==e.getChunk().getZ())
                hide(m);
    }
    @EventHandler public void join(PlayerJoinEvent e){ e.getPlayer().discoverRecipes(recipes); }

    @EventHandler(ignoreCancelled=true)
    public void extend(BlockPistonExtendEvent e){
        if(at(e.getBlock().getRelative(e.getDirection()))!=null || e.getBlocks().stream().anyMatch(b->
            at(b)!=null || at(b.getRelative(e.getDirection()))!=null))e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true)
    public void retract(BlockPistonRetractEvent e){
        if(e.getBlocks().stream().anyMatch(b->at(b)!=null))e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true)
    public void blast(BlockExplodeEvent e){e.blockList().removeIf(b->at(b)!=null);}
    @EventHandler(ignoreCancelled=true)
    public void blastEntity(org.bukkit.event.entity.EntityExplodeEvent e){e.blockList().removeIf(b->at(b)!=null);}
    Machine at(Block block){
        for(var m:machines) if(m.contains(block)) return m;
        return null;
    }
    boolean install(Machine m){
        if(games.ledger.state.disabled.contains(m.device().id) || !m.fits()) return false;
        var blocks=m.cells();
        for(Block b:blocks) if(at(b)!=null) return false;
        machines.add(m);
        if(!save()){ machines.remove(m); return false; }
        try {
            for(Block b:blocks) b.setType(Material.BARRIER,false);
            scenes.put(m,new Scene(m,parts.get(m.device()),games.ledger.state.faces.get(m.line())));
            return true;
        } catch(RuntimeException failure){
            uninstall(m);
            throw failure;
        }
    }
    boolean uninstall(Machine m){
        if(games.locked(m) || !machines.remove(m)) return false;
        if(!save()){ machines.add(m); return false; }
        hide(m);
        games.ledger.state.faces.remove(m.line());
        games.ledger.save();
        for(Block b:m.cells()) if(b.getType()==Material.BARRIER) b.setType(Material.AIR,false);
        return true;
    }
    private void dismantle(Player p,Machine m){
        if(uninstall(m)){
            var loc=m.origin().add(0,.35,0);
            m.world().dropItemNaturally(loc,m.device().item());
            m.world().playSound(loc,Sound.BLOCK_WOOD_BREAK,1,.8f);
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void breaking(BlockBreakEvent e){
        Machine m=at(e.getBlock());
        if(m==null) return;
        e.setCancelled(true);
        if(e.getPlayer().isSneaking()) dismantle(e.getPlayer(),m);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void fallback(BlockPlaceEvent e){
        if(Device.of(e.getItemInHand())!=null) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void interact(PlayerInteractEvent e){
        var b=e.getClickedBlock();
        if(b==null || (e.getAction()!=Action.RIGHT_CLICK_BLOCK && e.getAction()!=Action.LEFT_CLICK_BLOCK)) return;
        Player p=e.getPlayer();
        Machine m=at(b);
        boolean denied=e.useInteractedBlock()==Event.Result.DENY;
        boolean allowed=p.getGameMode()==GameMode.SURVIVAL || p.getGameMode()==GameMode.CREATIVE;
        if(m!=null){
            e.setCancelled(true);
            if(denied || !allowed || e.getHand()!=EquipmentSlot.HAND) return;
            if(e.getAction()==Action.LEFT_CLICK_BLOCK){
                if(p.isSneaking()) dismantle(p,m);
                return;
            }
            games.click(p,m,m.hit(p.getEyeLocation()));
            return;
        }
        if(e.getAction()!=Action.RIGHT_CLICK_BLOCK) return;
        Device d=Device.of(e.getItem());
        if(d==null || e.useItemInHand()==Event.Result.DENY || denied) return;
        if(games.ledger.state.disabled.contains(d.id)){
            e.setCancelled(true);p.sendActionBar(Component.text("Устройство отключено"));return;
        }
        if(!p.isSneaking() && b.getType().asBlockType().isInteractable()) return;
        e.setCancelled(true);
        if(!allowed) return;
        var target=b.getRelative(e.getBlockFace());
        var next=new Machine(d,target,p.getFacing().getOppositeFace());
        if(!install(next)){
            p.sendActionBar(Component.text("Нужно свободное место "+d.width+"×"+d.height+"×"+d.depth));
            return;
        }
        if(p.getGameMode()==GameMode.SURVIVAL){
            var inv=p.getInventory();
            var held=inv.getItem(e.getHand());
            held.subtract();
            inv.setItem(e.getHand(),held);
        }
        p.playSound(target.getLocation(),Sound.BLOCK_WOOD_PLACE,1,.85f);
    }
}






