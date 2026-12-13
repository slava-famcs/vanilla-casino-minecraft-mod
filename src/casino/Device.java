package casino;

import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

enum Device {
    SLOT("slot_machine","Игровой автомат",Material.DROPPER,"slot",1,2,1,
        .82,1.065,1,-1.43,0, "GVG","IBL",
        zone("lever",16,13,0,20,23,10),
        zone("intake",5.5,10,11,10.5,12.3,15),
        zone("payout",4,3,11,12,8,16),
        zone("reels",2,13,5,14,21.5,11),
        zone("light",5,24,10,11,29,12)),
    TABLE("roulette","Рулетка",Material.BARREL,"roulette",3,1,3,
        1.77,.96,1.77,0,-1.6,"GCG","PBP",
        zone("beacon",6,10,6,10,17,10),
        zone("die",6,3,19,10,7,23),
        zone("rotor",-2,8.3,-2,18,10,18)),
    WHEEL("fortune_wheel","Колесо фортуны",Material.NOTE_BLOCK,"wheel",3,3,1,
        1.06,1.06,1.23,0,-.25,"PGP","IBI",
        zone("intake",5.5,0,12,10.5,5.9,15),
        zone("button",5.7,6,9,10.3,8,14.5),
        zone("pointer",6.5,21,10,9.5,24,11.5),
        zone("dial",0,8,8,16,24,10.7));

    static final NamespacedKey MARK = new NamespacedKey("casino","device");
    final String id, title, model, top, middle;
    final Material material;
    final int width,height,depth;
    final float sx,sy,sz;
    final double ox,oz;
    final List<Zone> zones;

    Device(String id,String title,Material mat,String model,int w,int h,int d,
           double sx,double sy,double sz,double ox,double oz,String top,String middle,Zone... zones) {
        this.id=id; this.title=title; material=mat; this.model=model;
        width=w; height=h; depth=d;
        this.sx=(float)sx; this.sy=(float)sy; this.sz=(float)sz;
        this.ox=ox; this.oz=oz; this.top=top; this.middle=middle;
        this.zones=List.of(zones);
    }
    record Zone(String name,BoundingBox bounds) {}
    static Zone zone(String name,double x,double y,double z,double X,double Y,double Z){
        return new Zone(name,new BoundingBox(x,y,z,X,Y,Z));
    }
    String hit(Vector eye, Vector direction) {
        double nearest=Double.MAX_VALUE;
        String result="body";
        for(var zone:zones){
            var trace=zone.bounds.rayTrace(eye,direction,150);
            if(trace==null) continue;
            var p=trace.getHitPosition();
            double dist=eye.distanceSquared(p);
            if(dist<nearest){
                nearest=dist;
                result=zone.name;
            }
        }
        return result;
    }
    NamespacedKey key(){ return new NamespacedKey("casino",id); }
    static ItemStack model(Material mat,String path){
        ItemStack item=ItemStack.of(mat);
        item.editMeta(meta->meta.setItemModel(new NamespacedKey("casino",path)));
        return item;
    }
    ItemStack item(){
        var item=model(material,"devices/"+id);
        item.editMeta(meta->{
            meta.itemName(Component.text(title));
            meta.getPersistentDataContainer().set(MARK,PersistentDataType.STRING,id);
        });
        return item;
    }
    static Device of(ItemStack item){
        if(item==null || !item.hasItemMeta()) return null;
        String id=item.getPersistentDataContainer().get(MARK,PersistentDataType.STRING);
        for(Device d:values()) if(d.material==item.getType() && d.id.equals(id)) return d;
        return null;
    }
    ShapedRecipe recipe(){
        var recipe=new ShapedRecipe(key(),item()).shape(top,middle,"PRP");
        Map<Character,Material> ingredients=Map.of('G',Material.GOLD_INGOT,'V',Material.GLASS,
            'I',Material.IRON_INGOT,'B',material,'L',Material.LEVER,'P',Material.OAK_PLANKS,
            'R',Material.REDSTONE,'C',Material.COMPASS);
        ingredients.forEach((c,m)->{
            if((top+middle+"PRP").indexOf(c)>=0) recipe.setIngredient(c,m);
        });
        return recipe;
    }
}

