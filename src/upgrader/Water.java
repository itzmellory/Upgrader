package upgrader;
import arc.struct.IntMap;
import arc.struct.IntQueue;
import arc.struct.IntSeq;
import arc.struct.Seq;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Liquids;
import mindustry.type.UnitType;
import mindustry.world.Tile;
public class Water{
    private static final int BIG = 40;
    private static final IntMap<Scan> cache = new IntMap<>();
    private static class Scan{
        long time;
        final Seq<IntSeq> bodies = new Seq<>();
        final IntSeq sizes = new IntSeq();
    }
    public static void reset(){
        cache.clear();
    }
    public static boolean exists(UnitType unit){
        return !scan(radius(unit)).bodies.isEmpty();
    }
    public static Tile find(UnitType unit, float x, float y){
        Scan scan = scan(radius(unit));
        int largest = 0;
        for(int i = 0; i < scan.sizes.size; i++) largest = Math.max(largest, scan.sizes.get(i));
        int needed = largest >= BIG ? Math.max(BIG, largest / 4) : 0;
        Tile best = null;
        float distance = Float.MAX_VALUE;
        for(int i = 0; i < scan.bodies.size; i++){
            if(scan.sizes.get(i) < needed) continue;
            IntSeq body = scan.bodies.get(i);
            for(int j = 0; j < body.size; j++){
                Tile tile = Vars.world.tiles.geti(body.get(j));
                float dx = tile.worldx() - x, dy = tile.worldy() - y, next = dx * dx + dy * dy;
                if(next < distance){
                    distance = next;
                    best = tile;
                }
            }
        }
        return best;
    }
    private static int radius(UnitType unit){
        return Math.max(0, (int)(unit.hitSize / 16f));
    }
    private static boolean water(int x, int y){
        Tile tile = Vars.world.tile(x, y);
        return tile != null && tile.floor().isLiquid && tile.floor().liquidDrop == Liquids.water && !tile.solid();
    }
    private static boolean fits(int x, int y, int radius){
        for(int dx = -radius; dx <= radius; dx++){
            for(int dy = -radius; dy <= radius; dy++){
                if(!water(x + dx, y + dy)) return false;
            }
        }
        return true;
    }
    private static Scan scan(int radius){
        Scan scan = cache.get(radius);
        if(scan != null && Time.millis() - scan.time < 3000) return scan;
        scan = new Scan();
        scan.time = Time.millis();
        cache.put(radius, scan);
        int width = Vars.world.width(), height = Vars.world.height();
        boolean[] seen = new boolean[width * height];
        IntQueue queue = new IntQueue();
        for(int start = 0; start < width * height; start++){
            if(seen[start] || !water(start % width, start / width)) continue;
            IntSeq spots = new IntSeq();
            int size = 0;
            seen[start] = true;
            queue.addLast(start);
            while(queue.size > 0){
                int at = queue.removeFirst();
                int x = at % width, y = at / width;
                size++;
                if(fits(x, y, radius)) spots.add(at);
                for(int side = 0; side < 4; side++){
                    int nx = x + (side == 0 ? 1 : side == 1 ? -1 : 0), ny = y + (side == 2 ? 1 : side == 3 ? -1 : 0);
                    if(nx < 0 || ny < 0 || nx >= width || ny >= height || seen[ny * width + nx] || !water(nx, ny)) continue;
                    seen[ny * width + nx] = true;
                    queue.addLast(ny * width + nx);
                }
            }
            if(!spots.isEmpty()){
                scan.bodies.add(spots);
                scan.sizes.add(size);
            }
        }
        return scan;
    }
}
