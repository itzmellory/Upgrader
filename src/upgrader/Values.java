package upgrader;
import arc.struct.ObjectMap;
import arc.struct.ObjectSet;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.ctype.UnlockableContent;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.type.PayloadStack;
import mindustry.type.UnitType;
import mindustry.world.Block;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.blocks.production.Separator;
import mindustry.world.blocks.units.Reconstructor;
import mindustry.world.blocks.units.UnitAssembler;
import mindustry.world.blocks.units.UnitFactory;
import mindustry.world.consumers.ConsumeItems;
public class Values{
    private static final ObjectMap<String, Double> anchors = ObjectMap.of(
        "copper", 1.0, "lead", 1.2, "sand", 0.6, "scrap", 0.5, "coal", 2.0, "titanium", 8.0, "thorium", 30.0,
        "beryllium", 4.0, "tungsten", 18.0, "oxide", 14.0, "spore-pod", 5.0, "fissile-matter", 200.0, "dormant-cyst", 150.0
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
        if(content instanceof Item item) return Math.max(3.0, 2.0 + item.hardness * 2.0 + item.cost * 3.0);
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
        return ratio <= Config.active.tierGap ? 1.0 : Math.pow(Config.active.tierGap / ratio, 1.5);
    }
    public static double rawChance(UnlockableContent input, double inputValue, UnlockableContent target, int count){
        double prize = unit(target) * count;
        if(input == null || target == null || inputValue <= 0 || prize <= 0) return 0;
        return Math.min(Config.active.maxChance, Config.active.houseEdge * inputValue / prize) * tierFactor(input, target);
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
    private static class Recipe{
        final UnlockableContent result;
        final double count;
        final Seq<ItemStack> items = new Seq<>();
        final Seq<PayloadStack> payloads = new Seq<>();
        UnitType from;
        Recipe(UnlockableContent result, double count){
            this.result = result;
            this.count = count;
        }
        double cost(ObjectMap<UnlockableContent, Double> values){
            double sum = 0;
            for(ItemStack stack : items){
                Double value = values.get(stack.item);
                if(value == null) return Double.POSITIVE_INFINITY;
                sum += value * stack.amount;
            }
            for(PayloadStack stack : payloads){
                if(stack.item instanceof UnitType unit){
                    Double value = values.get(unit);
                    if(value == null) return Double.POSITIVE_INFINITY;
                    sum += value * stack.amount;
                }else if(stack.item instanceof Block block){
                    for(ItemStack part : block.requirements) sum += values.get(part.item, 3.0) * part.amount * stack.amount;
                }
            }
            if(from != null){
                Double value = values.get(from);
                if(value == null) return Double.POSITIVE_INFINITY;
                sum += value;
            }
            return sum <= 0 ? Double.POSITIVE_INFINITY : sum / count;
        }
    }
    private static Seq<Recipe> recipes(){
        Seq<Recipe> out = new Seq<>();
        for(Block block : Vars.content.blocks()){
            ConsumeItems consume = block.findConsumer(c -> c instanceof ConsumeItems);
            if(block instanceof GenericCrafter crafter && consume != null && crafter.outputItems != null){
                for(ItemStack result : crafter.outputItems){
                    Recipe recipe = new Recipe(result.item, result.amount);
                    recipe.items.addAll(consume.items);
                    out.add(recipe);
                }
            }else if(block instanceof UnitFactory factory){
                for(UnitFactory.UnitPlan plan : factory.plans){
                    Recipe recipe = new Recipe(plan.unit, 1);
                    recipe.items.addAll(plan.requirements);
                    out.add(recipe);
                }
            }else if(block instanceof Reconstructor reconstructor){
                for(UnitType[] upgrade : reconstructor.upgrades){
                    Recipe recipe = new Recipe(upgrade[1], 1);
                    recipe.from = upgrade[0];
                    if(consume != null) recipe.items.addAll(consume.items);
                    out.add(recipe);
                }
            }else if(block instanceof UnitAssembler assembler){
                for(UnitAssembler.AssemblerUnitPlan plan : assembler.plans){
                    Recipe recipe = new Recipe(plan.unit, 1);
                    if(plan.requirements != null) recipe.payloads.addAll(plan.requirements);
                    if(plan.itemReq != null) recipe.items.addAll(plan.itemReq);
                    out.add(recipe);
                }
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
                cost = Math.max(1, cost);
                if(recipe.result instanceof Item) cost *= Config.active.craftMultiplier;
                Double current = values.get(recipe.result);
                if(current == null || cost < current - 1.0E-6){
                    values.put(recipe.result, cost);
                    changed = true;
                }
            }
            if(!changed) break;
        }
    }
    private static ObjectMap<UnlockableContent, Double> compute(){
        ObjectMap<UnlockableContent, Double> values = new ObjectMap<>();
        ObjectSet<UnlockableContent> fixed = new ObjectSet<>();
        Seq<UnlockableContent> all = new Seq<>();
        all.addAll(Vars.content.items());
        all.addAll(Vars.content.units());
        for(UnlockableContent content : all){
            Double override = Config.active.overrides.get(id(content));
            if(override != null){
                values.put(content, override);
                fixed.add(content);
            }else if(content instanceof Item && anchors.containsKey(content.name)){
                values.put(content, anchors.get(content.name));
                fixed.add(content);
            }
        }
        Seq<Recipe> recipes = recipes();
        relax(recipes, values, fixed);
        for(int round = 0; round < 24; round++){
            if(!lootFloors(values)) break;
            relax(recipes, values, fixed);
        }
        return values;
    }
    private static boolean lootFloors(ObjectMap<UnlockableContent, Double> values){
        boolean raised = false;
        for(Block block : Vars.content.blocks()){
            if(!(block instanceof Separator separator)) continue;
            ConsumeItems consume = block.findConsumer(c -> c instanceof ConsumeItems);
            if(consume == null || consume.items.length != 1) continue;
            double total = 0, worth = 0;
            for(ItemStack result : separator.results){
                total += result.amount;
                worth += result.amount * values.get(result.item, 3.0);
            }
            Item input = consume.items[0].item;
            if(total <= 0 || Config.active.overrides.containsKey(id(input))) continue;
            double floor = worth / total / consume.items[0].amount;
            if(floor > values.get(input, 0.0) + 1.0E-6){
                values.put(input, floor);
                raised = true;
            }
        }
        return raised;
    }
}
s.get(input, 0.0) + 1.0E-6){
                values.put(input, floor);
                raised = true;
            }
        }
        return raised;
    }
}
