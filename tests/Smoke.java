package casino;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

public final class Smoke extends Casino {
    static void check(boolean valid,String message){
        if(!valid) throw new AssertionError(message);
    }
    void later(int ticks,Runnable action){
        Bukkit.getScheduler().runTaskLater(this,()->{
            try{action.run();}
            catch(Throwable ex){
                ex.printStackTrace();
                getLogger().severe("SMOKE FAILED");
                Bukkit.shutdown();
            }
        },ticks);
    }
    @Override public void onEnable(){
        super.onEnable();
        if(Boolean.getBoolean("casino.audit")){
            Bukkit.getScheduler().runTaskAsynchronously(this,()->{
                try{Audit.run(games.rules);getLogger().info("SMOKE PASS simulation");}
                catch(Throwable e){e.printStackTrace();getLogger().severe("SMOKE FAILED");}
                finally{Bukkit.getScheduler().runTask(this,()->Bukkit.shutdown());}
            });
        }else later(8,this::test);
    }
    void test(){
        World w=Bukkit.getWorlds().getFirst();
        check(w.getName().equals("world") && Bukkit.getPort()==25594,"Use isolated test server");
        int x=511,z=511;
        w.getChunkAt(x>>4,z>>4);
        
        if(!machines.isEmpty()){
            refresh();
            check(machines.size()==3 && scenes.size()==3,"reload count");
            GameTest.recovered(this);
            for(var m:List.copyOf(machines)){
                check(m.cells().stream().allMatch(b->b.getType()==Material.BARRIER),"persisted barriers");
                check(scenes.get(m).valid(),"restored display");
                check(uninstall(m) && !uninstall(m),"single dismantle");
                check(m.cells().stream().allMatch(b->b.getType().isAir()),"cleanup");
            }
            getLogger().info("SMOKE PASS restart");
            Bukkit.shutdown();
            return;
        }
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"casino reload");
        w.addPluginChunkTicket(x>>4,z>>4,this);
        new Clicks().run(this,w);
        for(var d:Device.values()){
            check(Device.of(ItemStack.of(d.material))==null,"vanilla");
            check(Device.of(d.item())==d,"PDC");
            var r=d.recipe();
            var items=String.join("",r.getShape()).chars().mapToObj(c->r.getIngredientMap().get((char)c)).toArray(ItemStack[]::new);
            check(Device.of(Bukkit.craftItem(items,w))==d,"craft "+d);
            for(var front:List.of(BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST)){
                var m=new Machine(d,w.getBlockAt(x,220,z),front);
                check(m.cells().size()==d.width*d.depth*d.height,"size");
                check(m.equals(Machine.parse(m.line())),"round trip");
                check(install(m) && !install(m),"placement");
                for(var b:m.cells()) check(at(b)==m && b.getType()==Material.BARRIER,"cell");
                for(var zone:d.zones){
                    var center=zone.bounds().getCenter();
                    var dir=zone.name().equals("rotor")||(d==Device.SLOT && zone.name().equals("intake"))||zone.name().equals("button")
                        ? new Vector(0,1,0) : new Vector(0,0,1);
                    if(zone.name().equals("rotor")) center.add(new Vector(5,0,0));
                    var eye=center.add(dir.clone().multiply(45)).add(new Vector(d.ox-8,0,d.oz-8))
                        .multiply(new Vector(d.sx,d.sy,d.sz)).multiply(1./16).rotateAroundY(m.angle());
                    var loc=m.origin().add(eye).setDirection(dir.multiply(-1).rotateAroundY(m.angle()));
                    check(m.hit(loc).equals(zone.name()),front+" expected "+zone.name()+" got "+m.hit(loc));
                }
                check(uninstall(m),"remove");
            }
            var m=new Machine(d,w.getBlockAt(x,200+5*d.ordinal(),z),BlockFace.SOUTH);
            check(install(m),"survivor");
            GameTest.play(this,m);
        }
        GameTest.math(this);
        later(240,()->{
            check(scenes.size()==3 && games.rounds.isEmpty(),"animation");
            w.removePluginChunkTicket(x>>4,z>>4,this);
            w.unloadChunkRequest(x>>4,z>>4);
            later(90,()->{
                check(!w.isChunkLoaded(x>>4,z>>4),"chunk unload");
                check(scenes.isEmpty(),"stale scenes");
                w.getChunkAt(x>>4,z>>4);
                refresh();
                check(scenes.size()==3,"chunk restore");
                GameTest.beforeRestart(this);
                getLogger().info("SMOKE PASS placement and chunk");
                Bukkit.shutdown();
            });
        });
    }
}









