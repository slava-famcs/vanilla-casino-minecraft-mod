package casino;

import java.util.*;
import org.bukkit.Material;
import org.bukkit.entity.*;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class Scene {
    private final Machine machine;
    private final Map<String,Vector3f> pivots;
    private final Map<String,ItemDisplay> displays=new HashMap<>();
    private Rules.Result resting;
    

    Scene(Machine m, Map<String,Vector3f> pivots,Rules.Result resting){
        this.resting=resting;
        machine=m;
        this.pivots=pivots;
        try {
            for(String part:pivots.keySet()){
                // All entities share one chunk, even when the footprint spans a border.
                var entity=m.world().spawn(m.origin(),ItemDisplay.class,d->{
                    d.setPersistent(false);
                    d.setInvulnerable(true);
                    d.setGravity(false);
                    d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                    d.setItemStack(Device.model(Material.PAPER,m.device().model+"/"+part));
                    d.setTransformation(pose(part,null));
                    d.setInterpolationDuration(m.device()==Device.TABLE?1:2);
                });
                displays.put(part,entity);
            }
        } catch(RuntimeException failure){
            remove();
            throw failure;
        }
    }
    boolean valid(){ return displays.values().stream().allMatch(Entity::isValid); }

    void remove(){ displays.values().forEach(Entity::remove); displays.clear(); }
    void draw(Round r){
        if(r.tick>=r.duration) resting=r.to;
        displays.forEach((key,d)->{
            if(key.equals("body")||key.equals("beacon")||key.equals("mount")||key.equals("light")) return;
            d.setInterpolationDelay(0);
            d.setTransformation(pose(key,r));
        });
    }
    void light(boolean lit){
        String key=switch(machine.device()){case SLOT->"light";case TABLE->"beacon";case WHEEL->"pointer";};
        displays.get(key).setBrightness(lit?new Display.Brightness(15,15):null);
    }
    Transformation pose(String key,Round round){
        var device=machine.device();
        var p=new Vector3f(pivots.get(key));
        var rot=new Quaternionf();
        Round.pose(key,p,rot,resting,round);
        // The client appends a Y half-turn when rendering an ItemDisplay.
        // Cancel it in item space, leaving the animated pivot and machine yaw intact.
        rot.rotateY(-(float)Math.PI);
        var yaw=new Quaternionf().rotateY((float)machine.angle());
        var scale=new Vector3f(device.sx,device.sy,device.sz);
        p.add((float)device.ox-8,0,(float)device.oz-8).mul(scale).div(16).rotate(yaw);
        return new Transformation(p,yaw,scale,rot);
    }
}


