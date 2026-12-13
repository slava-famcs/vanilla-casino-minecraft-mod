package casino;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Display;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import static casino.Rules.TAU;

/** A round belongs to the machine, not the loaded display entities. */
final class Round {
    final UUID id=UUID.randomUUID();
    final Device device;
    final Rules.Result from,to;
    final Map<UUID,Rules.Pay> payouts=new LinkedHashMap<>();
    final int duration,step;
    int tick;
    int tier;
    Round(Device d,Rules.Result previous,Rules.Result outcome,Rules rules){
        device=d; from=previous; to=outcome;
        duration=rules.duration(d);
        step=rules.num("slot.stagger");
    }
    static double angle(String key,Rules.Result r){
        if(r==null) return 0;
        if(key.startsWith("reel_")){
            int i=key.charAt(5)-'1';
            return (i-r.reels()[i])*TAU/4;
        }
        return switch(key){
            case "dial" -> r.index()*TAU/8;
            case "ball" -> r.index()*TAU/13;
            default -> 0;
        };
    }
    int stop(int i){return duration-(2-i)*step;}
    double position(String key){
        int start=0,end=duration,turns=3;
        if(key.startsWith("reel_")){
            int i=key.charAt(5)-'1';
            start=6;
            end=stop(i);
            turns=4+i;
        }else if(key.equals("rotor")){turns=2;end-=6;}
        else if(key.equals("ball")) turns=-4;
        double u=Math.clamp((tick-start)/(double)(end-start),0,1);
        double a=angle(key,from), b=angle(key,to);
        return a+(Math.IEEEremainder(b-a,TAU)+turns*TAU)*u*(2-u);
    }
    static void pose(String key,Vector3f p,Quaternionf rot,Rules.Result resting,Round round){
        float a=(float)(round==null?angle(key,resting):round.position(key));
        switch(key){
            case "lever" -> {
                if(round!=null) rot.rotateX((float)(1.65*Math.pow(Math.sin(Math.PI*Math.min(1,round.tick/20.0)),2)));
            }
            case "reel_1","reel_2","reel_3" -> rot.rotateX(a);
            case "dial" -> rot.rotateZ(a);
            case "pointer" -> {
                if(round!=null) rot.rotateZ((float)(.14*Math.sin(round.position("dial")*8)*Math.min(1,(round.duration-round.tick)/12.0)));
            }
            case "rotor" -> rot.rotateY(a);
            case "ball" -> {
                p.add((float)Math.sin(a)*5.12f,0,(float)Math.cos(a)*5.12f);
                rot.rotateY(a);
            }
        }
    }
    void effects(Machine m,Rules rules,Scene scene){
        int after=tick-duration-3;
        if(tick==1) sound(m,rules,Sound.BLOCK_LEVER_CLICK,1,1);
        if(tick<=duration){
            boolean stop=device==Device.SLOT && (tick==stop(0)||tick==stop(1)||tick==stop(2));
            if(stop) sound(m,rules,Sound.BLOCK_WOODEN_BUTTON_CLICK_OFF,.6f,1.15f);
            else if(tick%(3+tick*6/duration)==0)
                sound(m,rules,Sound.BLOCK_NOTE_BLOCK_HAT,.30f,1.7f-.9f*tick/duration);
        }
        if(after<0) return;
        int flash=rules.num("effects.flash");
        boolean lit=tier>0 && (after<flash || tier==3 && after%10<6);
        if(scene!=null) scene.light(lit);
        if(after==0 && tier==0) sound(m,rules,Sound.BLOCK_LEVER_CLICK,.27f,.72f);
        if(tier>0 && (after==0 || tier>=2 && (after==5||after==10) || tier==3 && after%8==0))
            sound(m,rules,Sound.BLOCK_NOTE_BLOCK_CHIME,.8f,(float)Math.pow(2,(after/4%6)*.15));
        int count=rules.num("effects.particles");
        if(tier>=2 && count>0 && after==0)
            m.world().spawnParticle(Particle.HAPPY_VILLAGER,m.origin().add(0,1,0),count,.6,.4,.6,.05);
        if(tier==3 && rules.cfg.getBoolean("effects.fireworks") && after%20==0){
            Location loc=m.origin().add(0,device.height+.45,0);
            sound(m,rules,Sound.ENTITY_FIREWORK_ROCKET_BLAST,.23f,1.25f);
            // Particle bursts only. No explosive entity is ever created.
            for(int i=0;i<count*2;i++){
                double a=TAU*i/(count*2);
                m.world().spawnParticle(Particle.FIREWORK,loc,0,Math.sin(a),.3+Math.cos(3*a),Math.cos(a),.22);
            }
        }
    }
    static void sound(Machine m,Rules r,Sound effect,float volume,float pitch){
        if(r.cfg.getBoolean("effects.sounds"))
            m.world().playSound(m.origin(),effect,volume*(float)r.rate("effects.volume"),pitch);
    }
}


