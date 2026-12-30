package upgrader;
import arc.Core;
import arc.struct.ObjectMap;
import arc.struct.ObjectSet;
import arc.util.Log;
import arc.util.serialization.Jval;
public class Config{
    private static final String KEY = "upgrader-balance-5";
    public static Config active = new Config();
    public static int version;
    public double houseEdge = 0.9;
    public double minChance = 0.01;
    public double maxChance = 0.8;
    public int spinTicks = 70;
    public int itemLimit = 500;
    public int unitLimit = 16;
    public int attemptLimit = 10;
    public int attemptWindowSeconds = 60;
    public double globalMultiplier = 1.0;
    public double unitMultiplier = 1.0;
    public double craftMultiplier = 1.2;
    public double tierGap = 3.0;
    public final ObjectMap<String, Double> overrides = new ObjectMap<>();
    public final ObjectMap<String, Double> multipliers = new ObjectMap<>();
    public final ObjectSet<String> blacklist = new ObjectSet<>();
    public static Config stored(){
        return parse(Core.settings.getString(KEY, "{}"));
    }
    public static void use(Config config){
        active = config;
        version++;
    }
    public void save(){
        Core.settings.put(KEY, write());
        Core.settings.forceSave();
    }
    public Config copy(){
        return parse(write());
    }
    public void sanitize(){
        houseEdge = clamp(houseEdge, 0.01, 1);
        minChance = clamp(minChance, 0, 1);
        maxChance = Math.max(clamp(maxChance, 0.01, 1), minChance);
        spinTicks = (int)clamp(spinTicks, 20, 600);
        itemLimit = (int)clamp(itemLimit, 1, 500);
        unitLimit = (int)clamp(unitLimit, 1, 16);
        unitMultiplier = clamp(unitMultiplier, 0.1, 10);
        craftMultiplier = clamp(craftMultiplier, 1, 3);
        tierGap = clamp(tierGap, 1, 50);
        attemptLimit = (int)clamp(attemptLimit, 0, 10000);
        attemptWindowSeconds = (int)clamp(attemptWindowSeconds, 0, 86400);
        globalMultiplier = clamp(globalMultiplier, 0.01, 1000);
    }
    public static double clamp(double value, double min, double max){
        return value >= min ? Math.min(value, max) : min;
    }
    public String write(){
        Jval root = Jval.newObject();
        root.put("houseEdge", Jval.valueOf(houseEdge));
        root.put("minChance", Jval.valueOf(minChance));
        root.put("maxChance", Jval.valueOf(maxChance));
        root.put("spinTicks", Jval.valueOf(spinTicks));
        root.put("itemLimit", Jval.valueOf(itemLimit));
        root.put("unitLimit", Jval.valueOf(unitLimit));
        root.put("unitMultiplier", Jval.valueOf(unitMultiplier));
        root.put("craftMultiplier", Jval.valueOf(craftMultiplier));
        root.put("tierGap", Jval.valueOf(tierGap));
        root.put("attemptLimit", Jval.valueOf(attemptLimit));
        root.put("attemptWindowSeconds", Jval.valueOf(attemptWindowSeconds));
        root.put("globalMultiplier", Jval.valueOf(globalMultiplier));
        root.put("overrides", writeMap(overrides));
        root.put("multipliers", writeMap(multipliers));
        Jval list = Jval.newArray();
        for(String id : blacklist) list.add(Jval.valueOf(id));
        root.put("blacklist", list);
        return root.toString(Jval.Jformat.plain);
    }
    private static Jval writeMap(ObjectMap<String, Double> map){
        Jval out = Jval.newObject();
        for(var entry : map) out.put(entry.key, Jval.valueOf(entry.value.doubleValue()));
        return out;
    }
    public static Config parse(String text){
        Config config = new Config();
        try{
            Jval root = Jval.read(text);
            config.houseEdge = number(root, "houseEdge", config.houseEdge);
            config.minChance = number(root, "minChance", config.minChance);
            config.maxChance = number(root, "maxChance", config.maxChance);
            config.spinTicks = (int)number(root, "spinTicks", config.spinTicks);
            config.itemLimit = (int)number(root, "itemLimit", config.itemLimit);
            config.unitLimit = (int)number(root, "unitLimit", config.unitLimit);
            config.unitMultiplier = number(root, "unitMultiplier", config.unitMultiplier);
            config.craftMultiplier = number(root, "craftMultiplier", config.craftMultiplier);
            config.tierGap = number(root, "tierGap", config.tierGap);
            config.attemptLimit = (int)number(root, "attemptLimit", config.attemptLimit);
            config.attemptWindowSeconds = (int)number(root, "attemptWindowSeconds", config.attemptWindowSeconds);
            config.globalMultiplier = number(root, "globalMultiplier", config.globalMultiplier);
            readMap(root.get("overrides"), config.overrides);
            readMap(root.get("multipliers"), config.multipliers);
            if(root.get("blacklist") != null){
                for(Jval id : root.get("blacklist").asArray()) config.blacklist.add(id.asString());
            }
        }catch(Exception e){
            Log.err("Upgrader config is broken, defaults are used", e);
        }
        config.sanitize();
        return config;
    }
    private static double number(Jval root, String name, double fallback){
        Jval value = root.get(name);
        return value == null ? fallback : value.asDouble();
    }
    private static void readMap(Jval object, ObjectMap<String, Double> into){
        if(object == null) return;
        for(var entry : object.asObject()){
            double value = entry.value.asDouble();
            if(value > 0 && !Double.isInfinite(value)) into.put(entry.key, value);
        }
    }
}
