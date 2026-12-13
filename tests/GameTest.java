package casino;

import java.util.*;
import org.bukkit.Material;
import static casino.Smoke.check;

final class GameTest {
    static final UUID first=new UUID(0,1),second=new UUID(0,2);
    static void play(Casino plugin,Machine m){
        var ledger=plugin.games.ledger;
        var console=org.bukkit.Bukkit.getConsoleSender();
        var world=m.world();
        for(Material mat:List.of(Material.DROPPER,Material.NOTE_BLOCK,Material.BARREL)){
            var stack=org.bukkit.inventory.ItemStack.of(mat);
            check(Device.of(stack)==null && !org.bukkit.Bukkit.getRecipesFor(stack).isEmpty(),"vanilla "+mat);
        }
        check(org.bukkit.Bukkit.getRecipesFor(org.bukkit.inventory.ItemStack.of(Material.CRAFTING_TABLE)).size()>0,"vanilla workbench");
        String id=Commands.id(m);
        var b=m.cells().getFirst();
        var e=new org.bukkit.event.block.BlockPistonExtendEvent(b,List.of(b),org.bukkit.block.BlockFace.NORTH);
        e.callEvent();
        check(e.isCancelled(),"piston guard");
        var ordinary=b.getRelative(0,6,0);
        var blast=new org.bukkit.event.entity.EntityExplodeEvent(null,m.origin(),new ArrayList<>(List.of(b,ordinary)),1,org.bukkit.ExplosionResult.DESTROY);
        blast.callEvent();
        check(blast.blockList().equals(List.of(ordinary)),"explosion filter");
        b.setType(Material.STONE,false);
        org.bukkit.Bukkit.dispatchCommand(console,"casino repair "+id);
        check(b.getType()==Material.STONE,"protect occupied cell");
        b.setType(Material.AIR,false);
        org.bukkit.Bukkit.dispatchCommand(console,"casino repair "+id);
        check(b.getType()==Material.BARRIER && plugin.scenes.get(m).valid(),"repair");
        plugin.refresh();
        check(world.getNearbyEntities(m.origin(),.3,.3,.3,e2->e2 instanceof org.bukkit.entity.ItemDisplay).size()
            ==plugin.parts.get(m.device()).size(),"duplicate displays");
        plugin.getLogger().info("SMOKE PASS vanilla recipes and display count "+m.device());
        org.bukkit.Bukkit.dispatchCommand(console,"casino disable "+m.device().id);
        check(ledger.state.disabled.contains(m.device().id),"disable");
        org.bukkit.Bukkit.dispatchCommand(console,"casino enable "+m.device().id);
        check(!ledger.state.disabled.contains(m.device().id),"enable");
        var bets=new HashMap<UUID,Ledger.Bet>();
        bets.put(first,new Ledger.Bet(Material.GOLD_INGOT,Map.of(13,64L)));
        if(m.device()==Device.TABLE){
            bets.put(second,new Ledger.Bet(Material.DIAMOND,Map.of(14,32L,0,32L)));
        }
        ledger.state.bets.put(m.line(),bets);
        plugin.games.start(m);
        plugin.games.start(m);
        check(!plugin.uninstall(m),"active dismantle");
        Round r=plugin.games.rounds.get(m);
        check(r!=null && ledger.bets(m).isEmpty(),"locked");
        if(m.device()==Device.TABLE){
            check(r.payouts.size()==2,"participants");
            check(r.payouts.get(first).items().isEmpty()!=r.payouts.get(second).items().isEmpty(),"shared roulette");
        }
    }
    static void math(Casino plugin){
        var rules=plugin.games.rules;
        for(int i=0;i<19;i++){
            int wins=0;
            for(int j=0;j<13;j++)if(Rules.wins(i,j)) wins++;
            check(wins==(i<13?1:6) && Rules.wins(i,0)==(i==0),"roulette odds");
        }
        for(var type:Rules.allowed){
            for(int n=0;n<10000;n++){
                var r=rules.roll(Device.SLOT,type);
                var pay=rules.pay(Device.SLOT,r,type,Map.of(0,10L));
                long distinct=Arrays.stream(r.reels()).distinct().count();
                check((distinct==3)==pay.items().isEmpty() && (distinct==2)==(r.index()==0),"visible slot");
                for(int i=0;i<3;i++){
                    int face=(int)Math.round(-Round.angle("reel_"+(i+1),r)*4/Rules.TAU);
                    check(Math.floorMod(face+i,4)==r.reels()[i],"reel orientation");
                }
            }
        }
        for(Device d:List.of(Device.TABLE,Device.WHEEL)){
            int count=d==Device.TABLE?13:8;
            for(int i=0;i<count;i++){
                var r=new Rules.Result(i,null);
                Round round=new Round(d,new Rules.Result(count-1,null),r,rules);
                round.tick=round.duration;
                check(Math.abs(Math.IEEEremainder(round.position(d==Device.TABLE?"ball":"dial")-i*Rules.TAU/count,Rules.TAU))<1e-6,"sector");
                var pay=rules.pay(d,r,Material.DIAMOND,Map.of(i,2500000000L));
                if(d==Device.TABLE)check(pay.items().getFirst().count()>=30000000000L,"large prize");
                else check(pay.items().isEmpty()==(i==3||i==6),"wheel prize");
            }
        }
        var jackpot=new Rules.Result(3,new int[]{3,3,3});
        check(rules.pay(Device.SLOT,jackpot,Material.DIAMOND,Map.of(0,3L)).tier()==3,"jackpot");
        var machine=plugin.machines.stream().filter(m->m.device()==Device.SLOT).findFirst().orElseThrow();
        var effect=new Round(Device.SLOT,null,jackpot,rules);
        effect.tier=3;
        effect.tick=effect.duration+3;
        effect.effects(machine,rules,plugin.scenes.get(machine));
        plugin.scenes.get(machine).light(false);
        var pick=Ledger.stack(new Rules.Prize(Material.DIAMOND_PICKAXE,3,4,3));
        check(pick.getAmount()==1 && pick.getEnchantments().size()==2,"indivisible");
        plugin.getLogger().info("SMOKE PASS 50000 slot outcomes, 19 bets, 21 sectors, large amounts, jackpot effects, enchanted reward");
    }
    static void beforeRestart(Casino plugin){
        var m=plugin.machines.stream().filter(k->k.device()==Device.TABLE).findFirst().orElseThrow();
        var g=plugin.games;
        g.ledger.state.due.clear();
        Map<Integer,Long> picks=new HashMap<>();
        for(int i=0;i<13;i++)picks.put(i,100L);
        g.ledger.state.bets.put(m.line(),Map.of(first,new Ledger.Bet(Material.DIAMOND,picks)));
        g.start(m);
        g.ledger.state.bets.put(plugin.machines.stream().filter(k->k.device()==Device.SLOT).findFirst().orElseThrow().line(),
            Map.of(second,new Ledger.Bet(Material.IRON_INGOT,Map.of(0,7L))));
        g.ledger.save();
    }
    static void recovered(Casino plugin){
        var ledger=plugin.games.ledger;
        check(ledger.state.due.values().stream().filter(d->d.owner().equals(first)&&d.prize().count()>=1200).count()==1,"pending win");
        check(ledger.state.due.values().stream().filter(d->d.owner().equals(second)&&d.prize().count()==7).count()==1,"pending refund");
        check(ledger.state.bets.isEmpty(),"no duplicate bets");
        var st=ledger.state.stats.get(first);
        check(st.total==4 && st.plays.size()==3 && st.highest.get("DIAMOND")==1300 && st.history.size()==4 && st.ticks>0,"statistics");
        org.bukkit.Bukkit.dispatchCommand(org.bukkit.Bukkit.getConsoleSender(),"casino stats "+first);
        ledger.state.stats.clear();
        plugin.getLogger().info("SMOKE PASS stats, repeated start, repair, disable, piston and explosion filters");
        ledger.state.due.clear();
        ledger.save();
        plugin.getLogger().info("SMOKE PASS restart during spin and unplayed refund");
    }
}



