package upgrader;
import arc.struct.ObjectMap;
import arc.struct.ObjectSet;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.content.Planets;
import mindustry.ctype.UnlockableContent;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.type.Planet;
import mindustry.type.UnitType;
import mindustry.world.Block;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.consumers.Consume;
import mindustry.world.consumers.ConsumeItems;
import mindustry.world.consumers.ConsumeLiquidBase;
public class Values{
    private static final ObjectMap<String, Double> anchors = ObjectMap.of(
        "copper", 1.0, "lead", 1.0, "sand", 0.5, "scrap", 0.6, "coal", 1.5, "titanium", 5.0, "thorium", 13.0,
        "beryllium", 3.0, "tungsten", 8.0, "spore-pod", 2.0, "fissile-matter", 40.0, "dormant-cyst", 30.0
    );
    private static ObjectMap<UnlockableContent, Double> table;
    private static int tableVersion = -1;
    private static Seq<UnlockableContent> catalog;
    public static String id(UnlockableContent content){
        return (content instanceof UnitType ? "unit:" : "item:") + content.name;
    }
    public static UnlockableContent find(String id){
        if(id == null) return null;
        if(id.startsWith("unit:")) return Vars.content.unit(id.substring(5));
        if(id.startsWith("item:")) return Vars.content.item(id.substring(5));
        return null;
    }
    public static boolean builtInBlacklisted(UnlockableContent content){
        if(content instanceof UnitType unit){
            return unit.internal || unit.isHidden() || raw(content) <= 0;
        }
        return ((Item)content).hidden;
    }
    public static boolean blacklisted(UnlockableContent content){
        return builtInBlacklisted(content) || Config.active.blacklist.contains(id(content));
    }
    public static double raw(UnlockableContent content){
        ensure();
        Double value = table.get(content);
        if(value != null) return value;
        if(content instanceof Item item) return Math.max(2.0, 1.0 + item.hardness * 2.0 + item.cost * 2.0);
        return 0;
    }
    public static double unit(UnlockableContent content){
        double type = content instanceof UnitType ? Config.active.unitMultiplier : 1.0;
        return raw(content) * type * Config.active.globalMultiplier * Config.active.multipliers.get(id(content), 1.0);
    }
    public static int limit(UnlockableContent content){
        return content instanceof UnitType ? Config.active.unitLimit : Config.active.itemLimit;
    }
    public static boolean allowed(UnlockableContent content){
        if(blacklisted(content)) return false;
        if(content instanceof UnitType unit){
            return !unit.isBanned() && unit.isOnPlanet(Vars.state.getPlanet()) && (!unit.naval || Water.exists(unit));
        }
        return itemOnPlanet((Item)content, Vars.state.getPlanet());
    }
    private static boolean itemOnPlanet(Item item, Planet planet){
        boolean serpulo = Items.serpuloItems.contains(item), erekir = Items.erekirItems.contains(item);
        if(planet == Planets.erekir) return erekir || !serpulo;
        if(planet == Planets.serpulo) return serpulo || !erekir;
        return true;
    }
    public static Seq<UnlockableContent> catalog(){
        ensure();
        if(catalog == null){
            Seq<UnlockableContent> out = new Seq<>();
            for(Item item : Vars.content.items()) if(!blacklisted(item)) out.add(item);
            for(UnitType unit : Vars.content.units()) if(!blacklisted(unit)) out.add(unit);
            out.sort((a, b) -> {
                int byValue = Double.compare(unit(a), unit(b));
                return byValue != 0 ? byValue : id(a).compareTo(id(b));
            });
            catalog = out;
        }
        return catalog;
    }
    public static double tierFactor(UnlockableContent input, UnlockableContent target){
        double stake = unit(input), prize = unit(target);
        if(stake <= 0 || prize <= 0) return 0;
        double ratio = prize / stake;
        return ratio <= Config.active.tierGap ? 1.0 : Math.pow(Config.active.tierGap / ratio, 3.0);
    }
    public static double tierFactor(UnlockableContent input, double inputValue, UnlockableContent target){
        double stake = target instanceof UnitType && input instanceof Item ? Math.sqrt(unit(input) * inputValue) : unit(input), prize = unit(target);
        if(stake <= 0 || prize <= 0) return 0;
        double ratio = prize / stake;
        return ratio <= Config.active.tierGap ? 1.0 : Math.pow(Config.active.tierGap / ratio, 3.0);
    }
    public static double rawChance(UnlockableContent input, double inputValue, UnlockableContent target, int count){
        double prize = unit(target) * count;
        if(input == null || target == null || inputValue <= 0 || prize <= 0) return 0;
        return Math.min(Config.active.maxChance, Config.active.houseEdge * inputValue / prize) * tierFactor(input, inputValue, target);
    }
    public static boolean playable(double chance){
        return chance > 0 && chance >= Config.active.minChance;
    }
    private static void ensure(){
        if(table != null && tableVersion == Config.version) return;
        tableVersion = Config.version;
        table = compute();
        catalog = null;
    }
    private static double powerPerSecond(Block block){
        return block.consPower == null ? 0 : block.consPower.usage * 60.0;
    }
    private static double liquidPerCraft(Block block, double craftTime){
        double sum = 0;
        for(Consume consume : block.consumers) if(consume instanceof ConsumeLiquidBase liquid) sum += liquid.amount * craftTime;
        return sum;
    }
    private static class Recipe{
        final Item result;
        final double count;
        final double surcharge;
        final Seq<ItemStack> items = new Seq<>();
        Recipe(Item result, double count, double surcharge){
            this.result = result;
            this.count = count;
            this.surcharge = surcharge;
        }
        double cost(ObjectMap<UnlockableContent, Double> values){
            double sum = surcharge;
            for(ItemStack stack : items){
                Double value = values.get(stack.item);
                if(value == null) return Double.POSITIVE_INFINITY;
                sum += value * stack.amount;
            }
            return sum <= 0 ? Double.POSITIVE_INFINITY : sum / count;
        }
    }
    private static Seq<Recipe> recipes(){
        Seq<Recipe> out = new Seq<>();
        for(Block block : Vars.content.blocks()){
            if(!(block instanceof GenericCrafter crafter) || crafter.outputItems == null) continue;
            ConsumeItems consume = block.findConsumer(c -> c instanceof ConsumeItems);
            if(consume == null) continue;
            double seconds = crafter.craftTime / 60.0;
            double surcharge = seconds * (0.1 + powerPerSecond(block) * 0.004) + liquidPerCraft(block, crafter.craftTime) * 0.01;
            for(ItemStack result : crafter.outputItems){
                Recipe recipe = new Recipe(result.item, result.amount, surcharge);
                recipe.items.addAll(consume.items);
                out.add(recipe);
            }
        }
        return out;
    }
    private static void relax(Seq<Recipe> recipes, ObjectMap<UnlockableContent, Double> values, ObjectSet<UnlockableContent> fixed){
        for(int pass = 0; pass < 24; pass++){
            boolean changed = false;
            for(Recipe recipe : recipes){
                if(fixed.contains(recipe.result)) continue;
                double cost = recipe.cost(values);
                if(Double.isInfinite(cost)) continue;
                cost = Math.max(1, cost) * Config.active.craftMultiplier;
                Double current = values.get(recipe.result);
                if(current == null || cost < current - 1.0E-6){
                    values.put(recipe.result, cost);
                    changed = true;
                }
            }
            if(!changed) break;
        }
    }
    private static UnitType reference(){
        UnitType found = Vars.content.unit("dagger");
        if(found == null) found = Vars.content.unit("stell");
        if(found != null) return found;
        for(UnitType unit : Vars.content.units()) if(!unit.internal && unit.estimateDps() > 0 && (found == null || strength(unit) < strength(found))) found = unit;
        return found;
    }
    private static double strength(UnitType unit){
        double hp = unit.health * (1.0 + unit.armor / 10.0);
        double utility = 6.0 + (unit.mineTier >= 0 ? 4.0 + 3.0 * unit.mineTier : 0) + (unit.buildSpeed > 0 ? 10.0 * unit.buildSpeed : 0) + 5.0 * unit.abilities.size;
        double move = Math.max(0.8, Math.min(1.5, 0.8 + 0.4 * Math.sqrt(Math.max(0, unit.speed) / 0.7)));
        double role = unit.flying ? 1.25 : unit.canBoost ? 1.1 : 1.0;
        return Math.sqrt(hp * (unit.estimateDps() + utility)) * move * role;
    }
    private static void units(ObjectMap<UnlockableContent, Double> values, ObjectSet<UnlockableContent> fixed){
        UnitType ref = reference();
        if(ref == null) return;
        double base = strength(ref);
        for(UnitType unit : Vars.content.units()){
            if(fixed.contains(unit) || unit.internal) continue;
            values.put(unit, Math.max(2.0, 30.0 * Math.pow(strength(unit) / base, 1.15)));
        }
    }
    private static ObjectMap<UnlockableContent, Double> compute(){
        ObjectMap<UnlockableContent, Double> values = new ObjectMap<>();
        ObjectSet<UnlockableContent> fixed = new ObjectSet<>();
        for(Item item : Vars.content.items()){
            Double override = Config.active.overrides.get(id(item));
            if(override != null){
                values.put(item, override);
                fixed.add(item);
            }else if(anchors.containsKey(item.name)){
                values.put(item, anchors.get(item.name));
                fixed.add(item);
            }
        }
        for(UnitType unit : Vars.content.units()){
            Double override = Config.active.overrides.get(id(unit));
            if(override != null){
                values.put(unit, override);
                fixed.add(unit);
            }
        }
        relax(recipes(), values, fixed);
        units(values, fixed);
        return values;
    }
}
