package upgrader.ui;
import arc.graphics.Pixmap;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureRegion;
public class Style{
    public static int ROOT_BORDER, ROOT_TOP, ROOT_BOTTOM, CARD_BORDER, CARD_TOP, CARD_BOTTOM, HEX, SLOT_BG = 0xff0b0d12, SLOT_BORDER;
    public static int TEXT = 0xffe6eaf2, DIM = 0xff8790a3, TRACK, ZONE_FROM, ZONE_TO, GOLD, FACE;
    public static int ACTION_BORDER, ACTION_TOP, ACTION_BOTTOM, ACTION_TEXT, PANEL_TOP, PANEL_BOTTOM;
    public static int themeId = 0;
    private static mindustry.type.Planet themed;
    private static boolean ready;
    static{
        theme(null);
    }
    public static void theme(mindustry.type.Planet planet){
        if(ready && planet == themed) return;
        ready = true;
        themed = planet;
        themeId++;
        if(planet != null && planet == mindustry.content.Planets.serpulo){
            ROOT_BORDER = 0xff5a4328; ROOT_TOP = 0xff241a12; ROOT_BOTTOM = 0xff150f0a;
            CARD_BORDER = 0xff4a3a2a; CARD_TOP = 0xff2f2318; CARD_BOTTOM = 0xff201710;
            HEX = 0x2eff9a3c; SLOT_BORDER = 0xff6a5238; TRACK = 0xff2a2018;
            ZONE_FROM = 0xffffc266; ZONE_TO = 0xffe8661a; GOLD = 0xffffb347; FACE = 0xff1a130d;
            ACTION_BORDER = 0xff6e3a10; ACTION_TOP = 0xffffc266; ACTION_BOTTOM = 0xffe8801f; ACTION_TEXT = 0xff2a1204;
            PANEL_TOP = 0xff2a1f15; PANEL_BOTTOM = 0xff1a130d;
        }else if(planet != null && planet == mindustry.content.Planets.erekir){
            ROOT_BORDER = 0xff2f5a66; ROOT_TOP = 0xff0f1c24; ROOT_BOTTOM = 0xff0a1218;
            CARD_BORDER = 0xff27424d; CARD_TOP = 0xff14262f; CARD_BOTTOM = 0xff0f1c24;
            HEX = 0x2e5ce6ff; SLOT_BORDER = 0xff3d6573; TRACK = 0xff16262e;
            ZONE_FROM = 0xff7df9ff; ZONE_TO = 0xff2e8cff; GOLD = 0xff6be4ff; FACE = 0xff0b1419;
            ACTION_BORDER = 0xff1b5b66; ACTION_TOP = 0xff7ae8f5; ACTION_BOTTOM = 0xff2fa3c0; ACTION_TEXT = 0xff04222a;
            PANEL_TOP = 0xff12242d; PANEL_BOTTOM = 0xff0b161c;
        }else{
            ROOT_BORDER = 0xff39415a; ROOT_TOP = 0xff171b24; ROOT_BOTTOM = 0xff0f121a;
            CARD_BORDER = 0xff2e3444; CARD_TOP = 0xff1e2330; CARD_BOTTOM = 0xff161a24;
            HEX = 0x2ecba24e; SLOT_BORDER = 0xff3d465e; TRACK = 0xff222836;
            ZONE_FROM = 0xffffe066; ZONE_TO = 0xffee8a2b; GOLD = 0xfff2c94c; FACE = 0xff12151d;
            ACTION_BORDER = 0xff6e5416; ACTION_TOP = 0xffe0b841; ACTION_BOTTOM = 0xffb0821f; ACTION_TEXT = 0xff241a03;
            PANEL_TOP = 0xff1b202c; PANEL_BOTTOM = 0xff12151d;
        }
    }
    public static int lerp(int from, int to, float t){
        if(from == to) return from;
        t = Math.max(0f, Math.min(1f, t));
        int out = 0;
        for(int shift = 0; shift < 32; shift += 8){
            int a = (from >>> shift) & 255, b = (to >>> shift) & 255;
            out |= ((int)(a + (b - a) * t) & 255) << shift;
        }
        return out;
    }
    public static int chanceColor(float chance){
        float t = Math.min(1f, (float)Math.sqrt(Math.max(0f, chance)));
        return 0xff000000 | (int)(232 - 156 * t) << 16 | (int)(59 + 158 * t) << 8 | (int)(59 + 41 * t);
    }
    public interface Sink{
        void run(int x1, int y, int x2, int argb);
    }
    private interface Mask{
        boolean test(float x, float y);
    }
    private interface Shade{
        int at(float x, float y);
    }
    public static void card(Sink sink, int x1, int y1, int x2, int y2, int radius, int border, int top, int bottom){
        rounded(sink, x1, y1, x2, y2, radius, border, border);
        rounded(sink, x1 + 1, y1 + 1, x2 - 1, y2 - 1, Math.max(1, radius - 1), top, bottom);
    }
    public static void rounded(Sink sink, int x1, int y1, int x2, int y2, int radius, int top, int bottom){
        int height = y2 - y1;
        if(height <= 0 || x2 <= x1) return;
        radius = Math.min(radius, Math.min(height / 2, (x2 - x1) / 2));
        for(int y = y1; y < y2; y++){
            int edge = Math.min(y - y1, y2 - 1 - y);
            int inset = edge >= radius ? 0 : radius - (int)Math.round(Math.sqrt(radius * radius - (radius - 1 - edge) * (radius - 1 - edge)));
            sink.run(x1 + inset, y, x2 - inset, lerp(top, bottom, (y - y1) / (float)Math.max(1, height - 1)));
        }
    }
    public static void rect(Sink sink, int x1, int y1, int x2, int y2, int argb){
        for(int y = y1; y < y2; y++) sink.run(x1, y, x2, argb);
    }
    public static void slot(Sink sink, int x, int y){
        rect(sink, x - 1, y - 1, x + 19, y + 19, SLOT_BORDER);
        rect(sink, x, y, x + 18, y + 18, SLOT_BG);
    }
    private static void rows(Sink sink, int minX, int minY, int maxX, int maxY, Mask mask, Shade shade, boolean smooth){
        for(int y = minY; y < maxY; y++){
            int start = -1, color = 0;
            for(int x = minX; x <= maxX; x++){
                int next = x < maxX ? sample(x, y, mask, shade, smooth) : 0;
                if(next != 0 && start < 0){
                    start = x;
                    color = next;
                }else if(start >= 0 && next != color){
                    sink.run(start, y, x, color);
                    start = next != 0 ? x : -1;
                    color = next;
                }
            }
        }
    }
    private static int sample(int x, int y, Mask mask, Shade shade, boolean smooth){
        if(!smooth) return mask.test(x + 0.5f, y + 0.5f) ? shade.at(x + 0.5f, y + 0.5f) : 0;
        int hits = 0;
        for(int sy = 0; sy < 4; sy++){
            for(int sx = 0; sx < 4; sx++){
                if(mask.test(x + (sx + 0.5f) / 4f, y + (sy + 0.5f) / 4f)) hits++;
            }
        }
        if(hits == 0) return 0;
        int argb = shade.at(x + 0.5f, y + 0.5f);
        int alpha = (argb >>> 24) * hits / 16;
        return alpha == 0 ? 0 : alpha << 24 | argb & 0xffffff;
    }
    private static float bearing(float dx, float dy){
        float deg = (float)Math.toDegrees(Math.atan2(dx, -dy));
        return deg < 0 ? deg + 360f : deg;
    }
    public static void arc(Sink sink, float cx, float cy, float inner, float outer, float start, float sweep, int from, int to, boolean smooth){
        if(sweep <= 0) return;
        float span = Math.min(sweep, 360f);
        float begin = ((start % 360f) + 360f) % 360f;
        float inner2 = inner * inner, outer2 = outer * outer;
        Mask mask = (px, py) -> {
            float dx = px - cx, dy = py - cy, d = dx * dx + dy * dy;
            if(d < inner2 || d > outer2) return false;
            return span >= 360f || (bearing(dx, dy) - begin + 360f) % 360f <= span;
        };
        Shade shade = (px, py) -> from == to ? from : lerp(from, to, ((bearing(px - cx, py - cy) - begin + 360f) % 360f) / span);
        rows(sink, (int)Math.floor(cx - outer) - 1, (int)Math.floor(cy - outer) - 1, (int)Math.ceil(cx + outer) + 1, (int)Math.ceil(cy + outer) + 1, mask, shade, smooth);
    }
    public static void quad(Sink sink, float[] xs, float[] ys, int argb, boolean smooth){
        float minX = Math.min(Math.min(xs[0], xs[1]), Math.min(xs[2], xs[3])), maxX = Math.max(Math.max(xs[0], xs[1]), Math.max(xs[2], xs[3]));
        float minY = Math.min(Math.min(ys[0], ys[1]), Math.min(ys[2], ys[3])), maxY = Math.max(Math.max(ys[0], ys[1]), Math.max(ys[2], ys[3]));
        Mask mask = (px, py) -> {
            boolean neg = false, pos = false;
            for(int i = 0; i < 4; i++){
                int j = (i + 1) & 3;
                float cross = (xs[j] - xs[i]) * (py - ys[i]) - (ys[j] - ys[i]) * (px - xs[i]);
                if(cross < -1.0E-4f) neg = true;
                if(cross > 1.0E-4f) pos = true;
                if(neg && pos) return false;
            }
            return true;
        };
        rows(sink, (int)Math.floor(minX), (int)Math.floor(minY), (int)Math.ceil(maxX) + 1, (int)Math.ceil(maxY) + 1, mask, (px, py) -> argb, smooth);
    }
    public static void ticks(Sink sink, float cx, float cy, float inner, float outer, int count, int majorEvery, int minor, int major){
        for(int i = 0; i < count; i++){
            boolean big = i % majorEvery == 0;
            float in = big ? inner - 1.5f : inner, out = big ? outer + 1f : outer, half = big ? 0.9f : 0.5f;
            double angle = Math.toRadians(360.0 * i / count);
            float sin = (float)Math.sin(angle), cos = (float)Math.cos(angle), px = cos * half, py = sin * half;
            quad(sink, new float[]{cx + sin * out + px, cx + sin * in + px, cx + sin * in - px, cx + sin * out - px}, new float[]{cy - cos * out + py, cy - cos * in + py, cy - cos * in - py, cy - cos * out - py}, big ? major : minor, false);
        }
    }
    public static void pointer(Sink sink, float cx, float cy, float tip, float base, float deg, float half, int argb){
        double angle = Math.toRadians(deg);
        float sin = (float)Math.sin(angle), cos = (float)Math.cos(angle);
        float bx = cx + sin * base, by = cy - cos * base;
        quad(sink, new float[]{cx + sin * tip, bx + cos * half, bx - cos * half, bx - cos * half}, new float[]{cy - cos * tip, by + sin * half, by - sin * half, by - sin * half}, argb, true);
    }
    public static void hexGrid(Sink sink, int x1, int y1, int x2, int y2, float size, int argb){
        boolean[] mask = new boolean[(x2 - x1) * (y2 - y1)];
        Sink mark = (a, y, b, color) -> {
            if(y < y1 || y >= y2) return;
            for(int x = Math.max(a, x1); x < Math.min(b, x2); x++) mask[(y - y1) * (x2 - x1) + x - x1] = true;
        };
        float stepX = size * 1.5f, stepY = (float)(Math.sqrt(3) * size);
        int cols = (int)Math.ceil((x2 - x1) / stepX) + 2, rows = (int)Math.ceil((y2 - y1) / stepY) + 2;
        for(int col = -1; col < cols; col++){
            for(int row = -1; row < rows; row++){
                float cx = x1 + col * stepX, cy = y1 + row * stepY + (col % 2 == 0 ? 0f : stepY * 0.5f);
                for(int edge = 0; edge < 6; edge++){
                    double a = Math.toRadians(60.0 * edge), b = Math.toRadians(60.0 * (edge + 1));
                    segment(mark, cx + (float)Math.cos(a) * size, cy + (float)Math.sin(a) * size, cx + (float)Math.cos(b) * size, cy + (float)Math.sin(b) * size, argb);
                }
            }
        }
        for(int y = y1; y < y2; y++){
            for(int x = x1; x < x2; x++){
                if(mask[(y - y1) * (x2 - x1) + x - x1]) sink.run(x, y, x + 1, argb);
            }
        }
    }
    private static void segment(Sink sink, float x1, float y1, float x2, float y2, int argb){
        float dx = x2 - x1, dy = y2 - y1, length = (float)Math.sqrt(dx * dx + dy * dy);
        if(length < 1.0E-4f) return;
        float nx = -dy / length * 0.5f, ny = dx / length * 0.5f;
        quad(sink, new float[]{x1 + nx, x2 + nx, x2 - nx, x1 - nx}, new float[]{y1 + ny, y2 + ny, y2 - ny, y1 - ny}, argb, false);
    }
    public static class Canvas implements Sink{
        public final int width, height;
        public final int[] pixels;
        public Canvas(int width, int height){
            this.width = width;
            this.height = height;
            pixels = new int[width * height];
        }
        @Override
        public void run(int x1, int y, int x2, int argb){
            if(y < 0 || y >= height) return;
            for(int x = Math.max(x1, 0); x < Math.min(x2, width); x++){
                pixels[y * width + x] = over(argb, pixels[y * width + x]);
            }
        }
        private static int over(int src, int dst){
            int sa = src >>> 24, da = dst >>> 24;
            if(sa == 0) return dst;
            if(sa == 255) return src;
            int alpha = sa + da * (255 - sa) / 255;
            if(alpha == 0) return 0;
            int out = alpha << 24;
            for(int shift = 0; shift < 24; shift += 8){
                out |= ((((src >> shift) & 255) * sa + ((dst >> shift) & 255) * da * (255 - sa) / 255) / alpha) << shift;
            }
            return out;
        }
        public TextureRegion bake(){
            Pixmap pixmap = new Pixmap(width, height);
            for(int y = 0; y < height; y++){
                for(int x = 0; x < width; x++){
                    int argb = pixels[y * width + x];
                    pixmap.setRaw(x, y, argb << 8 | argb >>> 24);
                }
            }
            Texture texture = new Texture(pixmap);
            texture.setFilter(Texture.TextureFilter.nearest);
            pixmap.dispose();
            return new TextureRegion(texture);
        }
    }
}
5) * da * (255 - sa) / 255) / alpha) << shift;
            }
            return out;
        }
        public TextureRegion bake(){
            Pixmap pixmap = new Pixmap(width, height);
            for(int y = 0; y < height; y++){
                for(int x = 0; x < width; x++){
                    int argb = pixels[y * width + x];
                    pixmap.setRaw(x, y, argb << 8 | argb >>> 24);
                }
            }
            Texture texture = new Texture(pixmap);
            texture.setFilter(Texture.TextureFilter.nearest);
            pixmap.dispose();
            return new TextureRegion(texture);
        }
    }
}
