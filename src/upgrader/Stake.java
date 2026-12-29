package upgrader;
import arc.struct.Seq;
import mindustry.ctype.UnlockableContent;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Unit;
import mindustry.type.Item;
import mindustry.type.UnitType;
public class Stake{
    public static boolean eligible(Unit unit){
        return unit.isValid() && !unit.spawnedByCore && !unit.isPlayer();
    }
    public static Seq<Unit> units(Team team, UnitType type){
        Seq<Unit> out = new Seq<>();
        for(Unit unit : team.data().units){
            if(unit.type == type && eligible(unit)) out.add(unit);
        }
        out.sort((a, b) -> {
            int byHealth = Float.compare(a.health / a.maxHealth, b.health / b.maxHealth);
            return byHealth != 0 ? byHealth : Integer.compare(a.id, b.id);
        });
        return out;
    }
    public static int available(Team team, UnlockableContent content){
        if(content instanceof Item item){
            Building core = team.core();
            return core == null ? 0 : core.items.get(item);
        }
        return units(team, (UnitType)content).size;
    }
    public static double value(Team team, UnlockableContent content, int count){
        if(content instanceof Item) return Values.unit(content) * count;
        Seq<Unit> units = units(team, (UnitType)content);
        double health = 0;
        for(int i = 0; i < Math.min(count, units.size); i++){
            Unit unit = units.get(i);
            health += Math.max(0.05, Math.min(1.0, unit.health / unit.maxHealth));
        }
        return Values.unit(content) * health;
    }
}
