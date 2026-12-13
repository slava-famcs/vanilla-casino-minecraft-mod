package casino;

import java.io.File;
import java.security.SecureRandom;
import java.util.*;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;

final class Rules {
    static final List<Material> allowed=List.of(Material.IRON_INGOT, Material.GOLD_INGOT,
        Material.EMERALD, Material.DIAMOND, Material.NETHERITE_INGOT);
    static final List<String> wheel=List.of("triple","refund","exchange","loss","mystery","special","loss","double");
    static final List<String> slot=List.of("pair","triple","emerald","jackpot");
    static final String[] symbols={"Яблоко","Золото","Изумруд","Алмаз"};
    static final String[] labels={"×3","Возврат","Обмен","Пусто","Сюрприз","Особый приз","Пусто","×2"};
    static final String[] groups={"Красное","Чёрное","Чётное","Нечётное","1–6","7–12"};
    static final double TAU=2*Math.PI;
    final SecureRandom rng=new SecureRandom();
    final YamlConfiguration cfg=new YamlConfiguration();
    record Profile(double luck,double upgrade,double epic,int unit){}
    record Prize(Material type,long count,int efficiency,int unbreaking){}
    record Pay(List<Prize> items,int tier){}
    record Result(int index,int[] reels) {
        String title(Device d){
            return switch(d){
                case SLOT -> symbols[reels[0]]+" · "+symbols[reels[1]]+" · "+symbols[reels[2]];
                case TABLE -> index==0?"Зелёный 0":(index%2==1?"Красное ":"Чёрное ")+index;
                case WHEEL -> labels[index];
            };
        }
    }
    final Map<Material,Profile> profiles=new EnumMap<>(Material.class);
    final Map<String,Map<Material,Double>> pools=new HashMap<>();
    final double[] chance=new double[4];
    final int[] factors=new int[4];
    static void require(boolean valid,String key){
        if(!valid) throw new IllegalArgumentException("settings.yml: "+key);
    }
    int num(String key){return cfg.getInt(key);}
    double rate(String key){return cfg.getDouble(key);}
    void integer(String key,int min,int max){require(cfg.isInt(key)&&num(key)>=min&&num(key)<=max,key);}
    void fraction(String key){
        require(cfg.get(key) instanceof Number && rate(key)>=0 && rate(key)<=1,key);
    }
    List<Double> list(String key,int n){
        var a=cfg.getDoubleList(key);
        require(a.size()==n && cfg.getList(key).size()==n && a.stream().allMatch(v->Double.isFinite(v)&&v>=0),key);
        return a;
    }
    Set<String> keys(String path){
        require(cfg.isConfigurationSection(path),path);
        return cfg.getConfigurationSection(path).getKeys(false);
    }
    Rules(File file) throws Exception {
        cfg.load(file);
        for(String name:keys("resources")){
            Material m=Material.matchMaterial(name);
            var v=list("resources."+name,4);
            require(m!=null && allowed.contains(m) && m.name().equals(name) && v.get(1)<=1 && v.get(2)<=1
                && v.get(3)>=1 && v.get(3)<=Integer.MAX_VALUE && v.get(3)==Math.floor(v.get(3)),name);
            profiles.put(m,new Profile(v.get(0),v.get(1),v.get(2),v.get(3).intValue()));
        }
        require(!profiles.isEmpty(),"resources");
        for(String pool:List.of("common","rare","epic","exchange")){
            Map<Material,Double> map=new LinkedHashMap<>();
            for(String name:keys("loot."+pool)){
                Material m=Material.matchMaterial(name);
                double w=rate("loot."+pool+"."+name);
                require(m!=null && m.isItem() && !m.isAir() && w>0 && Double.isFinite(w)
                    && (!pool.equals("exchange")||allowed.contains(m)),pool+"."+name);
                map.put(m,w);
            }
            require(map.size()>=(pool.equals("exchange")?2:1) && Double.isFinite(map.values().stream().mapToDouble(x->x).sum()),pool);
            pools.put(pool,map);
        }
        for(int i=0;i<4;i++){
            var v=list("slot."+slot.get(i),2);
            chance[i]=v.get(0);
            factors[i]=v.get(1).intValue();
            require(factors[i]>=1 && factors[i]==v.get(1),slot.get(i));
        }
        require(factors[0]<factors[1] && factors[1]<=factors[2] && factors[2]<factors[3],"slot payouts");
        for(String k:List.of("roulette.bonus","roulette.jackpot","wheel.jackpot","wheel.mystery-win","wheel.exchange","effects.volume")) fraction(k);
        for(var p:profiles.values()){
            require(chance[0]+chance[1]+p.luck*(chance[2]+chance[3])<=1,"slot probabilities");
            require(p.luck*(rate("roulette.jackpot")+rate("roulette.bonus"))<=1,"roulette bonuses");
            require(p.luck*rate("wheel.jackpot")+rate("wheel.mystery-win")<=1,"wheel mystery");
        }
        require(rate("wheel.exchange")>0,"wheel.exchange");
        require(cfg.getStringList("wheel.sectors").equals(wheel),"wheel.sectors");
        integer("roulette.sectors",13,13);
        integer("loot.efficiency",1,5);
        integer("loot.unbreaking",1,3);
        for(String k:List.of("roulette.exact","roulette.group","roulette.jackpot-extra","wheel.jackpot-pay","wheel.mystery-pay",
                "wheel.refund","wheel.double","wheel.triple","delivery.interval","delivery.radius","delivery.private-ticks",
                "delivery.recall","effects.flash","effects.celebration","roulette.warning")) integer(k,1,1000000);
        require(num("delivery.recall")>2*num("delivery.interval")+10,"delivery.recall");
        require(num("effects.celebration")>=20,"effects.celebration");
        integer("slot.ticks",80,100);
        integer("slot.stagger",2,12);
        integer("wheel.ticks",60,1200);
        integer("roulette.ticks",60,1200);
        integer("effects.particles",0,200);
        for(String k:List.of("effects.sounds","effects.fireworks")) require(cfg.isBoolean(k),k);
    }
    int duration(Device d){return num(d.model+".ticks");}
    static boolean wins(int bet,int n){
        if(bet<13) return bet==n;
        if(n==0) return false;
        return switch(bet){
            case 13,16 -> n%2==1;
            case 14,15 -> n%2==0;
            case 17 -> n<=6;
            case 18 -> n>=7;
            default -> false;
        };
    }
    Result roll(Device d,Material stake){
        if(d!=Device.SLOT) return new Result(rng.nextInt(d==Device.TABLE?13:8),null);
        double r=rng.nextDouble();
        int i=0;
        for(;i<4;i++) if((r-=chance[i]*(i>=2?profiles.get(stake).luck:1))<0) break;
        int a=switch(i){case 1->rng.nextInt(2);case 2,3->i;default->rng.nextInt(4);};
        int[] reels={a,a,a};
        if(i==0) reels[rng.nextInt(3)]=(a+1+rng.nextInt(3))%4;
        if(i==4){
            reels[1]=(a+1+rng.nextInt(3))%4;
            do reels[2]=rng.nextInt(4); while(reels[2]==a || reels[2]==reels[1]);
        }
        return new Result(i,reels);
    }
    Material pick(String group,Material except){
        var map=pools.get(group);
        double sum=0;
        for(var e:map.entrySet()) if(e.getKey()!=except) sum+=e.getValue();
        double v=rng.nextDouble()*sum;
        Material last=null;
        for(var e:map.entrySet()) if(e.getKey()!=except){
            last=e.getKey();
            if((v-=e.getValue())<0) break;
        }
        return last;
    }
    long rounded(double amount){
        long base=(long)amount;
        return base+(rng.nextDouble()<amount-base?1:0);
    }
    Pay pay(Device d,Result result,Material type,Map<Integer,Long> bets){
        long n=bets.values().stream().mapToLong(Long::longValue).reduce(0L,Math::addExact);
        List<Prize> items=new ArrayList<>();
        Profile p=profiles.get(type);
        long amount=0;
        int index=result.index;
        boolean special=false,jackpot=false;
        switch(d){
            case SLOT -> {
                if(index<4) amount=Math.multiplyExact(n,factors[index]);
                special=index==2;
                jackpot=index==3;
            }
            case TABLE -> {
                for(var entry:bets.entrySet()) if(wins(entry.getKey(),index)){
                    int multiplier=num(entry.getKey()<13?"roulette.exact":"roulette.group");
                    amount=Math.addExact(amount,Math.multiplyExact(entry.getValue(),multiplier));
                }
                if(amount>0){
                    double r=rng.nextDouble();
                    jackpot=r<p.luck*rate("roulette.jackpot");
                    special=r<p.luck*(rate("roulette.jackpot")+rate("roulette.bonus"));
                    // Only winning exposure counts, never inflate bonuses with losing bets.
                    n=amount;
                    if(jackpot) amount=Math.addExact(amount,Math.multiplyExact(n,num("roulette.jackpot-extra")));
                }
            }
            case WHEEL -> {
                String sector=wheel.get(index);
                switch(sector){
                    case "exchange" -> items.add(new Prize(pick("exchange",type),Math.max(1,rounded(n*rate("wheel.exchange"))),0,0));
                    case "special" -> special=true;
                    case "mystery" -> {
                        double r=rng.nextDouble()-p.luck*rate("wheel.jackpot");
                        jackpot=r<0;
                        if(jackpot || r<rate("wheel.mystery-win"))
                            amount=Math.multiplyExact(n,num(jackpot?"wheel.jackpot-pay":"wheel.mystery-pay"));
                        else special=true;
                    }
                    case "loss" -> {}
                    default -> amount=Math.multiplyExact(n,num("wheel."+sector));
                }
            }
        }
        if(amount>0) items.add(new Prize(type,amount,0,0));
        if(special || jackpot){
            String pool=rng.nextDouble()<p.upgrade ? (rng.nextDouble()<p.epic?"epic":"rare"):"common";
            Material reward=pick(pool,null);
            boolean tool=reward==Material.DIAMOND_PICKAXE;
            items.add(new Prize(reward,1+rounded((n-1)/(double)p.unit),tool?num("loot.efficiency"):0,tool?num("loot.unbreaking"):0));
        }
        return new Pay(items,jackpot?3:special||d==Device.SLOT&&index==1||d==Device.TABLE&&amount>0&&bets.containsKey(index)?2:items.isEmpty()?0:1);
    }
}


