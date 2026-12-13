package casino;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.util.Vector;

record Machine(Device device, UUID worldId, int x, int y, int z, BlockFace front) {
    Machine {
        if(Math.abs(front.getModX())+Math.abs(front.getModZ())!=1)
            throw new IllegalArgumentException("Expected cardinal facing");
    }
    Machine(Device device,Block b,BlockFace facing){
        this(device,b.getWorld().getUID(),b.getX(),b.getY(),b.getZ(),facing);
    }
    World world(){ return Bukkit.getWorld(worldId); }
    Location origin(){ return new Location(world(),x+.5,y,z+.5); }
    double angle(){ return Math.atan2(front.getModX(),front.getModZ()); }
    int radiusX(){ return (front.getModX()==0?device.width:device.depth)/2; }
    int radiusZ(){ return (front.getModZ()==0?device.width:device.depth)/2; }
    boolean contains(Block b){
        return b.getWorld().getUID().equals(worldId) && Math.abs(b.getX()-x)<=radiusX()
                && Math.abs(b.getZ()-z)<=radiusZ() && b.getY()>=y && b.getY()<y+device.height;
    }
    List<Block> cells(){
        var blocks=new ArrayList<Block>();
        var world=world();
        for(int i=x-radiusX();i<=x+radiusX();i++)
            for(int j=y;j<y+device.height;j++)
                for(int k=z-radiusZ();k<=z+radiusZ();k++) blocks.add(world.getBlockAt(i,j,k));
        return blocks;
    }
    boolean fits(){
        var w=world();
        if(y<w.getMinHeight() || y+device.height>w.getMaxHeight()) return false;
        for(var block:cells()) {
            if(!block.getType().isAir() || !w.getWorldBorder().isInside(block.getLocation().add(.5,0,.5))) return false;
            if(!w.getNearbyEntities(org.bukkit.util.BoundingBox.of(block),
                    e->e instanceof org.bukkit.entity.LivingEntity || e instanceof org.bukkit.entity.Vehicle).isEmpty()) return false;
        }
        return true;
    }
    // Inverse of the display translation, yaw and non-uniform scale.
    String hit(Location eye){
        Vector scale=new Vector(device.sx,device.sy,device.sz);
        var start=eye.toVector().subtract(origin().toVector()).rotateAroundY(-angle())
            .multiply(16).divide(scale).add(new Vector(8-device.ox,0,8-device.oz));
        var ray=eye.getDirection().rotateAroundY(-angle()).divide(scale).normalize();
        if(device!=Device.TABLE && start.getZ()<2 && start.getY()<device.height*16) return "body";
        return device.hit(start,ray);
    }
    String line(){ return device.id+" "+worldId+" "+x+" "+y+" "+z+" "+front.name(); }
    static Machine parse(String line){
        var a=line.split(" ");
        if(a.length!=6) throw new IllegalArgumentException(line);
        var d=Arrays.stream(Device.values()).filter(v->v.id.equals(a[0])).findFirst().orElseThrow();
        return new Machine(d,UUID.fromString(a[1]),Integer.parseInt(a[2]),Integer.parseInt(a[3]),
            Integer.parseInt(a[4]),BlockFace.valueOf(a[5]));
    }
}

