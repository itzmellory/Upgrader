package upgrader;
import arc.Core;
import arc.Events;
import arc.math.Mathf;
import arc.struct.ObjectMap;
import arc.struct.Seq;
import arc.util.Strings;
import arc.util.Time;
import arc.util.serialization.Jval;
import mindustry.Vars;
import mindustry.ctype.UnlockableContent;
import mindustry.entities.Units;
import mindustry.game.EventType.ResetEvent;
import mindustry.game.EventType.SaveWriteEvent;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Call;
import mindustry.gen.Player;
import mindustry.type.Item;
import mindustry.type.UnitType;
import mindustry.world.Tile;
import upgrader.ui.UpgraderDialog;
public class Net{
    private static final Seq<Pending> pending = new Seq<>();
    private static final ObjectMap<String, Seq<Long>> attempts = new ObjectMap<>();
    public static boolean canEdit = true;
    private static class Pending{
        Team team;
        UnlockableContent target;
        int count;
        long due;
    }
    public static class Result{
        public boolean win;
        public float angle;
        public float chance;
        public int ticks;
        public int cooldown;
    }
    public static void init(){
        Events.run(Trigger.update, Net::update);
        Events.on(ResetEvent.class, e -> {
            pending.clear();
            attempts.clear();
        });
        Events.on(SaveWriteEvent.class, e -> flush());
        Events.on(WorldLoadEvent.class, e -> {
            if(Vars.net.client()){
                canEdit = false;
                Core.app.post(Net::requestConfig);
            }else{
                canEdit = true;
                Config.use(Config.stored());
            }
        });
        Core.app.post(Net::handlers);
    }
    private static void handlers(){
        if(Vars.netServer != null){
            Vars.netServer.addPacketHandler("upg-config-get", (player, text) -> sendConfig(player));
            Vars.netServer.addPacketHandler("upg-config-set", (player, text) -> {
                if(!player.admin) return;
                Config config = Config.parse(text);
                config.save();
                Config.use(config);
                for(Player other : mindustry.gen.Groups.player) sendConfig(other);
            });
            Vars.netServer.addPacketHandler("upg-start", (player, text) -> {
                String[] parts = text.split("\\|");
                if(parts.length != 4) return;
                Result result = start(player, Values.find(parts[0]), Strings.parseInt(parts[1], 0), Values.find(parts[2]), Strings.parseInt(parts[3], 0));
                if(result == null){
                    Call.clientPacketReliable(player.con, "upg-deny", Integer.toString(cooldown(player.uuid())));
                }else{
                    Call.clientPacketReliable(player.con, "upg-result", (result.win ? 1 : 0) + "|" + result.angle + "|" + result.chance + "|" + result.ticks + "|" + result.cooldown);
                }
            });
        }
        if(!Vars.headless && Vars.netClient != null){
            Vars.netClient.addPacketHandler("upg-config", text -> {
                if(!Vars.net.client()) return;
                Jval root = Jval.read(text);
                canEdit = root.getBool("canEdit", false);
                Config.use(Config.parse(root.getString("config", "{}")));
                UpgraderDialog.onCooldown(root.getInt("cooldown", 0));
            });
            Vars.netClient.addPacketHandler("upg-result", text -> {
                String[] parts = text.split("\\|");
                if(parts.length != 5) return;
                Result result = new Result();
                result.win = parts[0].equals("1");
                result.angle = Strings.parseFloat(parts[1], 0f);
                result.chance = Strings.parseFloat(parts[2], 0f);
                result.ticks = Strings.parseInt(parts[3], 70);
                result.cooldown = Strings.parseInt(parts[4], 0);
                UpgraderDialog.onResult(result);
            });
            Vars.netClient.addPacketHandler("upg-deny", text -> {
                UpgraderDialog.onDeny();
                UpgraderDialog.onCooldown(Strings.parseInt(text, 0));
            });
        }
    }
    private static void sendConfig(Player player){
        Jval root = Jval.newObject();
        root.put("config", Jval.valueOf(Config.active.write()));
        root.put("canEdit", Jval.valueOf(player.admin));
        root.put("cooldown", Jval.valueOf(cooldown(player.uuid())));
        Call.clientPacketReliable(player.con, "upg-config", root.toString(Jval.Jformat.plain));
    }
    public static void requestConfig(){
        if(Vars.net.client()) Call.serverPacketReliable("upg-config-get", "");
    }
    public static void saveConfig(Config config){
        config.sanitize();
        if(Vars.net.client()){
            if(canEdit) Call.serverPacketReliable("upg-config-set", config.write());
        }else{
            config.save();
            Config.use(config);
        }
    }
    public static void requestStart(UnlockableContent input, int inputCount, UnlockableContent target, int targetCount){
        if(Vars.net.client()){
            Call.serverPacketReliable("upg-start", Values.id(input) + "|" + inputCount + "|" + Values.id(target) + "|" + targetCount);
            return;
        }
        Result result = start(Vars.player, input, inputCount, target, targetCount);
        if(result == null){
            UpgraderDialog.onDeny();
            UpgraderDialog.onCooldown(cooldown(Vars.player.uuid()));
        }else{
            UpgraderDialog.onResult(result);
        }
    }
    public static boolean infinite(Team team){
        return Vars.state.rules.infiniteResources || team.rules().infiniteResources;
    }
    public static int clampTarget(Team team, UnlockableContent target, int count){
        int max = Math.min(Config.active.maxTargetCount, target instanceof UnitType ? 16 : Config.active.stackSize);
        if(target instanceof UnitType unit && unit.useUnitCap){
            int waiting = pending.sum(p -> p.team == team && p.target == unit ? p.count : 0);
            max = Math.min(max, Math.max(0, Units.getCap(team) - team.data().countType(unit) - waiting));
        }
        return Math.max(0, Math.min(max, count));
    }
    private static Result start(Player player, UnlockableContent input, int inputCount, UnlockableContent target, int targetCount){
        if(player == null || !(input instanceof Item item) || target == null) return null;
        Team team = player.team();
        Building core = team.core();
        if(core == null || Values.blacklisted(input) || Values.blacklisted(target)) return null;
        if(inputCount < 1 || inputCount > Config.active.stackSize) return null;
        if(!infinite(team) && core.items.get(item) < inputCount) return null;
        if(target instanceof UnitType unit && (unit.isBanned() || !Units.canCreate(team, unit))) return null;
        int count = clampTarget(team, target, targetCount);
        if(count < 1 || cooldown(player.uuid()) > 0) return null;
        record(player.uuid());
        double chance = Values.chance(Values.unit(input) * inputCount, Values.unit(target) * count);
        boolean win = Math.random() < chance;
        if(!infinite(team)) core.items.remove(item, inputCount);
        Result result = new Result();
        result.win = win;
        result.chance = (float)chance;
        result.angle = landingAngle(chance, win);
        result.ticks = Config.active.spinTicks;
        result.cooldown = cooldown(player.uuid());
        if(win){
            Pending next = new Pending();
            next.team = team;
            next.target = target;
            next.count = count;
            next.due = Time.millis() + result.ticks * 50L;
            pending.add(next);
        }
        return result;
    }
    private static float landingAngle(double chance, boolean win){
        float zone = (float)(chance * 360.0);
        float span = win ? zone : 360f - zone;
        float margin = Math.min(1.5f, span * 0.2f);
        float offset = margin + Mathf.random() * Math.max(0.01f, span - margin * 2f);
        return win ? offset : (zone + offset) % 360f;
    }
    private static void update(){
        for(int i = pending.size - 1; i >= 0; i--){
            if(Time.millis() >= pending.get(i).due) grant(pending.remove(i));
        }
    }
    private static void flush(){
        while(!pending.isEmpty()) grant(pending.pop());
    }
    private static void grant(Pending win){
        Building core = win.team.core();
        if(core == null) return;
        if(win.target instanceof Item item){
            core.items.add(item, win.count);
            return;
        }
        UnitType unit = (UnitType)win.target;
        float x = core.x, y = core.y + core.block.size * Vars.tilesize;
        if(unit.naval){
            Tile best = null;
            float distance = Float.MAX_VALUE;
            for(Tile tile : Vars.world.tiles){
                if(!tile.floor().isLiquid || tile.solid()) continue;
                float next = core.dst2(tile.worldx(), tile.worldy());
                if(next < distance){
                    distance = next;
                    best = tile;
                }
            }
            if(best != null){
                x = best.worldx();
                y = best.worldy();
            }
        }
        for(int i = 0; i < win.count; i++) unit.spawn(win.team, x + Mathf.range(12f), y + Mathf.range(12f));
    }
    public static int cooldown(String uuid){
        int limit = Config.active.attemptLimit;
        long window = Config.active.attemptWindowSeconds * 1000L;
        Seq<Long> recent = attempts.get(uuid);
        if(limit <= 0 || window <= 0 || recent == null) return 0;
        long now = Time.millis();
        recent.removeAll(time -> time <= now - window);
        if(recent.size < limit) return 0;
        return (int)Math.max(1L, (recent.first() + window - now + 999L) / 1000L);
    }
    private static void record(String uuid){
        if(Config.active.attemptLimit > 0 && Config.active.attemptWindowSeconds > 0) attempts.get(uuid, Seq::new).add(Time.millis());
    }
}
