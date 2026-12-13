package casino;

import java.lang.reflect.Proxy;
import org.bukkit.*;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.util.Vector;

/** Real Paper events and inventory stacks, synthetic player instead of a network connection. */
final class Clicks {
    boolean sneak;
    ItemStack held;
    Location eye;
    int space;
    int added;

    void run(Casino plugin, World world){
        var floor=world.getBlockAt(511,225,511);
        Smoke.check(floor.getType().isAir(),"test floor");
        floor.setType(Material.STONE);
        var hand=EquipmentSlot.HAND;
        var inv=(PlayerInventory)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{PlayerInventory.class},
            (obj,method,args)->switch(method.getName()){
                case "getItem","getItemInMainHand" -> held;
                case "getStorageContents" -> new ItemStack[]{ItemStack.of(Material.GOLD_INGOT,64-space)};
                case "addItem" -> {
                    added+=((ItemStack[])args[0])[0].getAmount();
                    yield new java.util.HashMap<>();
                }
                case "setItemInMainHand" -> {held=(ItemStack)args[0];yield null;}
                case "setItem" -> {held=(ItemStack)args[1]; yield null;}
                default -> throw new UnsupportedOperationException(method.getName());
            });
        var id=java.util.UUID.randomUUID();
        var data=ItemStack.of(Material.STONE).getItemMeta().getPersistentDataContainer();
        var player=(Player)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{Player.class},
            (obj,method,args)->switch(method.getName()){
                case "getGameMode" -> GameMode.SURVIVAL;
                case "isSneaking" -> sneak;
                case "getWorld" -> world;
                case "getLocation" -> floor.getLocation();
                case "isDead" -> false;
                case "getUniqueId" -> id;
                case "getName" -> "Tester";
                case "getPersistentDataContainer" -> data;
                case "saveData" -> null;
                case "getFacing" -> BlockFace.NORTH;
                case "getEyeLocation" -> eye.clone();
                case "getInventory" -> inv;
                case "playSound","sendActionBar" -> null;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        try {
            for(Device d:Device.values()){
                var cell=floor.getRelative(BlockFace.UP);
                sneak=false;
                plugin.games.lastDeposit.clear();
                held=ItemStack.of(d.material);
                var normal=new PlayerInteractEvent(player,Action.RIGHT_CLICK_BLOCK,held,floor,BlockFace.UP,hand);
                normal.callEvent();
                Smoke.check(normal.useItemInHand()!=org.bukkit.event.Event.Result.DENY && plugin.at(cell)==null,"vanilla place");
                held=d.item();
                held.setAmount(2);
                new PlayerInteractEvent(player,Action.RIGHT_CLICK_BLOCK,held,floor,BlockFace.UP,hand).callEvent();
                var machine=plugin.at(cell);
                Smoke.check(machine!=null && held.getAmount()==1,"survival consumption "+d);
                new PlayerInteractEvent(player,Action.RIGHT_CLICK_BLOCK,held,floor,BlockFace.UP,hand).callEvent();
                Smoke.check(held.getAmount()==1,"overlap does not consume item");
                Games g=plugin.games;
                held=ItemStack.of(Material.GOLD_INGOT,64);
                if(d!=Device.TABLE){
                    var zone=d.zones.stream().filter(z->z.name().equals("intake")).findFirst().orElseThrow();
                    var target=zone.bounds().getCenter().add(new Vector(d.ox-8,0,d.oz-8))
                        .multiply(new Vector(d.sx,d.sy,d.sz)).multiply(1./16);
                    eye=machine.origin().add(target).add(0,0,3).setDirection(new Vector(0,0,-1));
                    new PlayerInteractEvent(player,Action.RIGHT_CLICK_BLOCK,held,cell,BlockFace.SOUTH,hand).callEvent();
                } else {
                    g.new Board(machine,player).render();
                    g.deposit(player,machine,13,false);
                }
                g.deposit(player,machine,1,true);
                Smoke.check(held.getAmount()==63,"same-tick guard "+d);
                g.lastDeposit.clear();
                g.deposit(player,machine,1,true);
                Smoke.check(g.ledger.bets(machine).get(id).total()==64,"stack");
                held=ItemStack.of(Material.DIAMOND);
                g.lastDeposit.clear();
                g.deposit(player,machine,1,true);
                Smoke.check(held.getAmount()==1 && g.locked(machine) && !plugin.uninstall(machine),"mixed bet or dismantle");
                held=ItemStack.of(Material.AIR);
                sneak=true;
                g.click(player,machine,"body");
                Smoke.check(g.ledger.bets(machine).isEmpty(),"refund");
                var due=g.ledger.state.due.values().stream().filter(v->v.owner().equals(id)).findFirst().orElseThrow();
                Smoke.check(due.prize().count()==64,"refund quantity");
                var physical=g.ledger.spawn(machine,player,due);
                Smoke.check(physical.isValid() && Ledger.marked(physical) && !physical.canPlayerPickup() && !physical.isPersistent(),"protected drop");
                var ledger=g.ledger;
                var key=ledger.state.due.entrySet().stream().filter(e->e.getValue().owner().equals(id)).findFirst().orElseThrow().getKey();
                var hopper=new org.bukkit.event.inventory.InventoryPickupItemEvent(
                    Bukkit.createInventory(null,org.bukkit.event.inventory.InventoryType.HOPPER),physical);
                hopper.callEvent();
                Smoke.check(hopper.isCancelled(),"hopper");
                ledger.live.put(key,physical);
                space=0;
                added=0;
                Smoke.check(!ledger.collect(key,player,player,12),"full inventory");
                space=7;
                Smoke.check(ledger.collect(key,player,player,12) && added==7 && !physical.isValid(),"partial pickup");
                Smoke.check(!ledger.collect(key,player,player,12) && ledger.state.due.get(key).prize().count()==57,"duplicate");
                var token=java.util.UUID.randomUUID();
                var tx=new Ledger.Transfer(token,machine.line(),Material.GOLD_INGOT,7,2,key);
                ledger.state.pending.put(id,tx);
                ledger.reconcile(player);
                Smoke.check(ledger.state.due.get(key).prize().count()==57,"uncommitted pickup");
                ledger.state.pending.put(id,tx);
                data.set(Ledger.RECEIPT,org.bukkit.persistence.PersistentDataType.STRING,token.toString());
                ledger.reconcile(player);
                ledger.reconcile(player);
                Smoke.check(ledger.state.due.get(key).prize().count()==55,"committed receipt replay");
                g.ledger.state.due.values().removeIf(v->v.owner().equals(id));
                new PlayerInteractEvent(player,Action.LEFT_CLICK_BLOCK,null,cell,BlockFace.SOUTH,hand).callEvent();
                Smoke.check(plugin.at(cell)==null,"dismantle");
                var drops=world.getNearbyEntities(machine.origin(),1,1,1,e->e instanceof Item i && Device.of(i.getItemStack())==d);
                Smoke.check(drops.size()==1,"one drop");
                drops.forEach(Entity::remove);
            }
        }finally{floor.setType(Material.AIR);}
        plugin.getLogger().info("SMOKE PASS player events, full inventory, partial claim, replay");
    }
}




