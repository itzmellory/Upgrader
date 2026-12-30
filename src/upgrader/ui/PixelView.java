package upgrader.ui;
import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Font;
import arc.graphics.g2d.TextureRegion;
import arc.input.KeyCode;
import arc.math.Mathf;
import arc.scene.Element;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.util.Strings;
import arc.util.Time;
import mindustry.Vars;
import mindustry.ui.Fonts;
public abstract class PixelView extends Element implements PixelFont.Dot, Style.Sink{
    public static final int WIDTH = 288, HEIGHT = 240;
    private static final int[][] DIGITS = {
        {7,5,5,5,7}, {2,6,2,2,7}, {7,1,7,4,7}, {7,1,7,1,7}, {5,5,7,1,1}, {7,4,7,1,7},
        {7,4,7,5,7}, {7,1,1,1,1}, {7,5,7,5,7}, {7,5,7,1,7}, {5,5,6,5,5}, {5,7,7,5,5}
    };
    private static TextureRegion background;
    private static int backgroundTheme = -1;
    protected float scale = 1f, left, top, mouseX = -100, mouseY = -100, alpha = 1f;
    protected float offsetX, offsetY, zoom = 1f;
    private float pressX, pressY, lastDragY;
    private long pressTime, shownAt;
    private long lastFrame = -10;
    private KeyCode pressButton;
    private boolean dragged;
    private final Color color = new Color();
    protected PixelView(){
        addListener(new InputListener(){
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button){
                if(pointer != 0) return false;
                Core.scene.setKeyboardFocus(PixelView.this);
                Core.scene.setScrollFocus(PixelView.this);
                pressX = mouseX = toX(x);
                pressY = mouseY = lastDragY = toY(y);
                pressTime = Time.millis();
                pressButton = button;
                dragged = false;
                pressed(mouseX, mouseY);
                return true;
            }
            @Override
            public void touchDragged(InputEvent event, float x, float y, int pointer){
                mouseX = toX(x);
                mouseY = toY(y);
                if(Math.abs(mouseX - pressX) > 4 || Math.abs(mouseY - pressY) > 4){
                    if(!dragged) dragStart(pressX, pressY);
                    dragged = true;
                }
                if(dragged) dragging(mouseX, mouseY);
                if(Math.abs(mouseY - lastDragY) >= 18){
                    swiped(mouseY < lastDragY ? 1 : -1);
                    lastDragY = mouseY;
                }
            }
            @Override
            public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button){
                mouseX = toX(x);
                mouseY = toY(y);
                if(dragged) released(mouseX, mouseY);
                else click(mouseX, mouseY, pressButton == KeyCode.mouseRight || Time.millis() - pressTime > 400);
                if(Vars.mobile) mouseX = mouseY = -100;
            }
            @Override
            public boolean mouseMoved(InputEvent event, float x, float y){
                mouseX = toX(x);
                mouseY = toY(y);
                return false;
            }
            @Override
            public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY){
                wheel((int)Math.signum(amountY));
                return true;
            }
            @Override
            public boolean keyDown(InputEvent event, KeyCode key){
                return key(key);
            }
            @Override
            public boolean keyTyped(InputEvent event, char symbol){
                return typed(symbol);
            }
        });
    }
    protected void pressed(float mx, float my){}
    protected void dragStart(float mx, float my){}
    protected void dragging(float mx, float my){}
    protected void released(float mx, float my){}
    protected void swiped(int direction){}
    protected void wheel(int direction){}
    protected boolean key(KeyCode key){
        return false;
    }
    protected boolean typed(char symbol){
        return false;
    }
    protected abstract void click(float mx, float my, boolean alternate);
    protected abstract void paint();
    protected void appeared(){}
    private float toX(float x){
        return (x + this.x - left) / scale;
    }
    private float toY(float y){
        return (top - y - this.y) / scale;
    }
    protected static boolean inBox(float mx, float my, float x, float y, float w, float h){
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    protected boolean hover(float x, float y, float w, float h){
        return inBox(mouseX, mouseY, x, y, w, h);
    }
    protected static float backOut(float t){
        float u = t - 1f;
        return 1f + 2.70158f * u * u * u + 1.70158f * u * u;
    }
    @Override
    public void draw(){
        validate();
        Style.theme(Vars.state.getPlanet());
        long frame = Core.graphics.getFrameId();
        if(frame - lastFrame > 1){
            shownAt = Time.millis();
            appeared();
        }
        lastFrame = frame;
        float open = Mathf.clamp((Time.millis() - shownAt) / 260f);
        float fit = Math.min(width / (WIDTH + 8f), height / (HEIGHT + 8f));
        float base = fit >= 2f ? (float)Math.floor(fit) : fit;
        scale = base * zoom * (0.75f + 0.25f * backOut(open));
        alpha = parentAlpha * Math.min(1f, open * 2f);
        left = x + (width - WIDTH * scale) / 2f + offsetX * base;
        top = y + (height + HEIGHT * scale) / 2f - offsetY * base;
        if(open >= 1f && offsetX == 0 && offsetY == 0){
            left = (int)left;
            top = (int)top;
        }
        paint();
        Draw.color();
    }
    protected void panel(){
        if(background == null || backgroundTheme != Style.themeId){
            backgroundTheme = Style.themeId;
            Style.Canvas canvas = new Style.Canvas(WIDTH, HEIGHT);
            Style.card(canvas, 0, 0, WIDTH, HEIGHT, 6, Style.ROOT_BORDER, Style.ROOT_TOP, Style.ROOT_BOTTOM);
            background = canvas.bake();
        }
        image(background, 0, 0, WIDTH, HEIGHT);
    }
    @Override
    public void rect(float rx, float ry, float w, float h, int argb){
        color.argb8888(argb);
        color.a *= alpha;
        Draw.color(color);
        Fill.crect(left + rx * scale, top - (ry + h) * scale, w * scale, h * scale);
    }
    @Override
    public void run(int x1, int y1, int x2, int argb){
        rect(x1, y1, x2 - x1, 1, argb);
    }
    protected static int fade(int argb, float amount){
        return (int)((argb >>> 24) * Mathf.clamp(amount)) << 24 | argb & 0xffffff;
    }
    protected void image(TextureRegion region, float ix, float iy, float w, float h){
        image(region, ix, iy, w, h, 1f, 0f);
    }
    protected void image(TextureRegion region, float ix, float iy, float w, float h, float opacity, float rotation){
        Draw.color(1f, 1f, 1f, alpha * opacity);
        Draw.rect(region, left + (ix + w / 2f) * scale, top - (iy + h / 2f) * scale, w * scale, h * scale, rotation);
    }
    protected void icon(TextureRegion region, float ix, float iy, float size, float opacity){
        float ratio = size / Math.max(region.width, region.height);
        float w = region.width * ratio, h = region.height * ratio;
        image(region, ix + (size - w) / 2f, iy + (size - h) / 2f, w, h, opacity, 0f);
    }
    protected static String compact(long value){
        if(value < 1000) return Long.toString(value);
        if(value < 10000) return value / 1000 + "." + value % 1000 / 100 + "K";
        if(value < 1000000) return value / 1000 + "K";
        if(value < 10000000) return value / 1000000 + "." + value % 1000000 / 100000 + "M";
        return Math.min(999, value / 1000000) + "M";
    }
    protected void count(long value, float rightX, float bottomY){
        String label = compact(value);
        int w = -1;
        for(int i = 0; i < label.length(); i++) w += label.charAt(i) == '.' ? 2 : 4;
        float tx = rightX - w, ty = bottomY - 5;
        rect(tx - 1, ty - 1, w + 2, 7, 0xc0000000);
        for(int i = 0; i < label.length(); i++){
            char symbol = label.charAt(i);
            if(symbol == '.'){
                rect(tx, ty + 4, 1, 1, 0xffffffff);
                tx += 2;
                continue;
            }
            int[] rows = DIGITS[symbol == 'K' ? 10 : symbol == 'M' ? 11 : symbol - '0'];
            for(int row = 0; row < 5; row++){
                for(int bit = 0; bit < 3; bit++){
                    if((rows[row] & (4 >> bit)) != 0) rect(tx + bit, ty + row, 1, 1, 0xffffffff);
                }
            }
            tx += 4;
        }
    }
    protected float textWidth(String value){
        return PixelFont.supports(value) ? PixelFont.width(value) : value.length() * 6;
    }
    protected void text(String value, float tx, float ty, float size, int argb, boolean shadow){
        String clean = Strings.stripColors(value);
        if(PixelFont.supports(clean)) PixelFont.draw(this, clean, tx, ty, size, argb, shadow);
        else foreign(clean, tx, ty, size, argb);
    }
    protected void text(String value, float tx, float ty, int argb, boolean shadow){
        text(value, tx, ty, 1f, argb, shadow);
    }
    protected void fitted(String value, float tx, float ty, float max, int argb, boolean shadow){
        float size = Math.min(1f, max / Math.max(1f, textWidth(value)));
        text(value, tx, ty + (1f - size) * 4f, size, argb, shadow);
    }
    protected void centered(String value, float cx, float ty, float max, int argb){
        float w = textWidth(value);
        float size = Math.min(1f, max / Math.max(1f, w));
        text(value, (float)Math.floor(cx - w * size / 2f), ty + (1f - size) * 4f, size, argb, true);
    }
    private arc.struct.Seq<String> wrap(String value, float max){
        arc.struct.Seq<String> lines = new arc.struct.Seq<>();
        String line = "";
        for(String word : value.split(" ")){
            String next = line.isEmpty() ? word : line + " " + word;
            if(!line.isEmpty() && textWidth(next) > max){
                lines.add(line);
                line = word;
            }else{
                line = next;
            }
        }
        lines.add(line);
        return lines;
    }
    protected void block(String title, String hint, float cx, float ty, float w, float h){
        float size = 1f;
        arc.struct.Seq<String> first = wrap(title, w), second = wrap(hint, w);
        while(size > 0.55f){
            first = wrap(title, w / size);
            second = wrap(hint, w / size);
            float widest = 0;
            for(String line : first) widest = Math.max(widest, textWidth(line));
            for(String line : second) widest = Math.max(widest, textWidth(line));
            if(((first.size + second.size) * 9 + 3) * size <= h && widest * size <= w) break;
            size -= 0.05f;
        }
        for(String line : first){
            text(line, cx - textWidth(line) * size / 2f, ty, size, Style.TEXT, false);
            ty += 9 * size;
        }
        ty += 3 * size;
        for(String line : second){
            text(line, cx - textWidth(line) * size / 2f, ty, size, Style.DIM, false);
            ty += 9 * size;
        }
    }
    private void foreign(String value, float tx, float ty, float size, int argb){
        Font font = Fonts.def;
        float oldX = font.getData().scaleX, oldY = font.getData().scaleY;
        boolean integer = font.usesIntegerPositions();
        font.setUseIntegerPositions(false);
        font.getData().setScale(9f * scale * size / font.getData().lineHeight * oldY);
        color.argb8888(argb);
        color.a *= alpha;
        font.setColor(color);
        font.draw(value, left + tx * scale, top - ty * scale);
        font.getData().setScale(oldX, oldY);
        font.setUseIntegerPositions(integer);
        font.setColor(Color.white);
    }
    protected void button(float bx, float by, float w, float h, String label, int labelColor, boolean selected, boolean active){
        boolean lit = active && hover(bx, by, w, h);
        int border = selected ? Style.GOLD : 0xff39415a, upper = selected ? 0xff3a3420 : 0xff262c3a, lower = selected ? 0xff2a2517 : 0xff1e232e;
        if(lit){
            border = Style.lerp(border, 0xffffffff, 0.35f);
            upper = Style.lerp(upper, 0xffffffff, 0.12f);
            lower = Style.lerp(lower, 0xffffffff, 0.12f);
        }
        if(!active){
            border = 0xff2a2f3c;
            upper = 0xff272b38;
            lower = 0xff20232e;
            labelColor = 0xff5a6172;
        }
        float lift = lit ? 1 : 0;
        Style.card(this, (int)bx, (int)(by - lift), (int)(bx + w), (int)(by + h - lift), 3, border, upper, lower);
        centered(label, bx + w / 2f, by + (h - 8) / 2f - lift, w - 4, labelColor);
    }
    protected void tooltip(arc.struct.Seq<String> lines, arc.struct.Seq<Integer> colors){
        float widest = 0;
        for(String line : lines) widest = Math.max(widest, textWidth(Strings.stripColors(line)));
        float size = Math.min(1f, (WIDTH - 16) / Math.max(1f, widest));
        float w = widest * size, h = lines.size * 10;
        float tx = (int)mouseX + 12, ty = (int)mouseY - 14 - (Vars.mobile ? h : 0);
        if(tx + w + 4 > WIDTH) tx = Math.max(5, mouseX - 12 - w);
        tx = Mathf.clamp(tx, 5, Math.max(5, WIDTH - w - 5));
        ty = Mathf.clamp(ty, 5, HEIGHT - h - 5);
        rect(tx - 3, ty - 4, w + 6, h + 8, 0xf0100010);
        rect(tx - 4, ty - 3, w + 8, h + 6, 0xf0100010);
        rect(tx - 3, ty - 3, w + 6, 1, 0x505000ff);
        rect(tx - 3, ty + h + 2, w + 6, 1, 0x5028007f);
        rect(tx - 3, ty - 2, 1, h + 4, 0x503c00bf);
        rect(tx + w + 2, ty - 2, 1, h + 4, 0x503c00bf);
        for(int i = 0; i < lines.size; i++) text(lines.get(i), tx, ty + i * 10 + 1, size, colors.get(i), true);
    }
}
