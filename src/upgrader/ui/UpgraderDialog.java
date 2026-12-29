package upgrader.ui;
import arc.Core;
import arc.Input.TextInput;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Font;
import arc.graphics.g2d.TextureRegion;
import arc.input.KeyCode;
import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.scene.Element;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.ui.Dialog;
import arc.struct.Seq;
import arc.util.Strings;
import arc.util.Time;
import mindustry.Vars;
import mindustry.ctype.UnlockableContent;
import mindustry.gen.Building;
import mindustry.gen.Sounds;
import mindustry.type.Item;
import mindustry.type.UnitType;
import mindustry.ui.Fonts;
import upgrader.Config;
import upgrader.Net;
import upgrader.Values;
import java.util.Locale;
public class UpgraderDialog{
    private static final int WIDTH = 288, HEIGHT = 240;
    private static final int INPUT_X = 40, INPUT_Y = 34, TARGET_X = 230, TARGET_Y = 34;
    private static final float WHEEL_CX = 144f, WHEEL_CY = 70f;
    private static final int INV_X = 63, INV_Y = 160, HOTBAR_Y = 218;
    private static final int GRID_X = 18, GRID_Y = 44, COLS = 14, ROWS = 9, CELL = 18;
    private static final int AMOUNT_Y = 80, BAR_Y = 98;
    private static final String[] PRESETS = {"x2", "x4", "x8", "30%", "50%", "70%"};
    private static final int[] PRESET_COLORS = {0xffe6eaf2, 0xffe6eaf2, 0xffe6eaf2, 0xffe8574c, 0xfff2c94c, 0xff4cd964};
    private static TextureRegion panel, wheel;
    private static int wheelKey = -1;
    private static arc.audio.Sound tickSound, winSound, loseSound, clickSound;
    private static Dialog dialog;
    private static View view;
    public static void init(){
        tickSound = Vars.tree.loadSound("upgrader-tick");
        winSound = Vars.tree.loadSound("upgrader-win");
        loseSound = Vars.tree.loadSound("upgrader-lose");
        clickSound = Vars.tree.loadSound("upgrader-click");
    }
    public static void open(){
        if(dialog != null && dialog.isShown()) return;
        if(Vars.player.team().core() == null) return;
        if(view == null) view = new View();
        view.reset();
        dialog = new Dialog();
        dialog.clearChildren();
        dialog.setFillParent(true);
        dialog.add(view).grow();
        dialog.show();
        Core.scene.setKeyboardFocus(view);
        Core.scene.setScrollFocus(view);
        if(Vars.net.client()) Net.requestConfig();
        else onCooldown(Net.cooldown(Vars.player.uuid()));
    }
    public static void onResult(Net.Result result){
        if(view != null) view.start(result);
    }
    public static void onDeny(){
        if(view != null) view.waiting = false;
    }
    public static void onCooldown(int seconds){
        if(view != null) view.cooldownUntil = Time.millis() + seconds * 1000L;
    }
    private static void play(arc.audio.Sound sound, float pitch){
        if(sound != null) sound.play(0.35f * Core.settings.getInt("sfxvol", 100) / 100f * 2f, pitch, 0f);
    }
    private static String tr(String key, Object... args){
        return args.length == 0 ? Core.bundle.get("upgrader." + key) : Core.bundle.format("upgrader." + key, args);
    }
    private static String format(double value){
        long rounded = Math.round(value);
        if(rounded >= 1000000L) return String.format(Locale.ROOT, "%.1fM", rounded / 1000000.0);
        return rounded >= 10000L ? String.format(Locale.ROOT, "%.1fK", rounded / 1000.0) : Long.toString(rounded);
    }
    private static String percent(double chance){
        return String.format(Locale.ROOT, "%.2f%%", chance * 100.0);
    }
    private static boolean inBox(float mx, float my, int x, int y, int w, int h){
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    private static class View extends Element implements PixelFont.Dot, Style.Sink{
        private Item input, carried;
        private int inputCount, carriedCount;
        private UnlockableContent target;
        private int targetCount = 1;
        boolean waiting;
        long cooldownUntil;
        private boolean spinning, spun, spinWin, lastWin;
        private long spinStart, spinDuration, flashUntil;
        private float spinAngle, spinChance;
        private int lastTick;
        private boolean pickerOpen;
        private String query = "";
        private final Seq<UnlockableContent> filtered = new Seq<>();
        private int scrollRow, invScroll, configSeen;
        private float scale = 1f, left, top, mouseX, mouseY;
        private float pressX, pressY, dragY;
        private long pressTime;
        private KeyCode pressButton;
        private boolean dragged;
        private final Vec2 point = new Vec2();
        private final Color color = new Color();
        View(){
            addListener(new InputListener(){
                @Override
                public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button){
                    if(pointer != 0) return false;
                    Core.scene.setKeyboardFocus(View.this);
                    Core.scene.setScrollFocus(View.this);
                    pressX = mouseX = toX(x);
                    pressY = mouseY = dragY = toY(y);
                    pressTime = Time.millis();
                    pressButton = button;
                    dragged = false;
                    return true;
                }
                @Override
                public void touchDragged(InputEvent event, float x, float y, int pointer){
                    mouseX = toX(x);
                    mouseY = toY(y);
                    if(Math.abs(mouseX - pressX) > 4 || Math.abs(mouseY - pressY) > 4){
                        if(!dragged && carried == null && !pickerOpen) pickUp(pressX, pressY, false);
                        dragged = true;
                    }
                    if(pickerOpen && Math.abs(mouseY - dragY) >= CELL){
                        scroll(mouseY < dragY ? 1 : -1);
                        dragY = mouseY;
                    }
                }
                @Override
                public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button){
                    mouseX = toX(x);
                    mouseY = toY(y);
                    if(dragged){
                        if(!pickerOpen && carried != null && inBox(mouseX, mouseY, INPUT_X, INPUT_Y, 18, 18)) place(carriedCount);
                        return;
                    }
                    boolean alternate = pressButton == KeyCode.mouseRight || Time.millis() - pressTime > 400;
                    click(mouseX, mouseY, alternate);
                }
                @Override
                public boolean mouseMoved(InputEvent event, float x, float y){
                    mouseX = toX(x);
                    mouseY = toY(y);
                    return false;
                }
                @Override
                public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY){
                    scroll((int)Math.signum(amountY));
                    return true;
                }
                @Override
                public boolean keyDown(InputEvent event, KeyCode key){
                    if(key == KeyCode.escape || key == KeyCode.back){
                        if(pickerOpen) pickerOpen = false;
                        else close();
                        return true;
                    }
                    if(pickerOpen && key == KeyCode.backspace && !query.isEmpty()){
                        query = query.substring(0, query.length() - 1);
                        refilter();
                    }
                    return true;
                }
                @Override
                public boolean keyTyped(InputEvent event, char symbol){
                    if(pickerOpen && symbol >= 32 && symbol != 127 && query.length() < 64){
                        query += symbol;
                        refilter();
                    }
                    return true;
                }
            });
        }
        void reset(){
            input = carried = null;
            inputCount = carriedCount = 0;
            target = null;
            targetCount = 1;
            waiting = spinning = spun = pickerOpen = false;
            flashUntil = 0;
            query = "";
            scrollRow = invScroll = 0;
        }
        private void close(){
            carried = null;
            dialog.hide();
        }
        private float toX(float x){
            return (x + this.x - left) / scale;
        }
        private float toY(float y){
            return (top - y - this.y) / scale;
        }
        private int available(Item item){
            Building core = Vars.player.team().core();
            if(core == null) return 0;
            int count = Net.infinite(Vars.player.team()) ? Math.max(Config.active.stackSize, core.items.get(item)) : core.items.get(item);
            if(item == input && !spinning) count -= inputCount;
            if(item == carried) count -= carriedCount;
            return Math.max(0, count);
        }
        private Seq<Item> inventory(){
            Seq<Item> out = new Seq<>();
            for(Item item : Vars.content.items()){
                if(available(item) > 0) out.add(item);
            }
            return out;
        }
        private Item inventoryAt(float mx, float my){
            Seq<Item> items = inventory();
            for(int i = 0; i < 36; i++){
                int index = i + invScroll * 9;
                if(index < items.size && inBox(mx, my, INV_X + i % 9 * CELL, i < 27 ? INV_Y + i / 9 * CELL : HOTBAR_Y, CELL, CELL)) return items.get(index);
            }
            return null;
        }
        private void pickUp(float mx, float my, boolean half){
            if(spinning || waiting) return;
            if(inBox(mx, my, INPUT_X, INPUT_Y, 18, 18) && input != null){
                int take = half ? (inputCount + 1) / 2 : inputCount;
                carried = input;
                carriedCount = take;
                inputCount -= take;
                if(inputCount == 0) input = null;
                return;
            }
            Item item = inventoryAt(mx, my);
            if(item == null || Values.blacklisted(item)) return;
            int amount = Math.min(Config.active.stackSize, available(item));
            carriedCount = half ? (amount + 1) / 2 : amount;
            carried = item;
        }
        private void place(int amount){
            if(spinning || waiting || carried == null) return;
            if(input == null || input == carried){
                int moved = Math.min(amount, Config.active.stackSize - (input == null ? 0 : inputCount));
                inputCount = (input == null ? 0 : inputCount) + moved;
                input = carried;
                carriedCount -= moved;
                if(carriedCount <= 0) carried = null;
            }else{
                Item swap = input;
                int swapCount = inputCount;
                input = carried;
                inputCount = carriedCount;
                carried = swap;
                carriedCount = swapCount;
            }
        }
        private int maxCount(){
            if(target == null) return 1;
            return Math.max(1, Math.min(Config.active.maxTargetCount, target instanceof UnitType ? 16 : Config.active.stackSize));
        }
        private void setCount(int count){
            int next = Mathf.clamp(count, 1, maxCount());
            if(next != targetCount){
                targetCount = next;
                play(clickSound, 1.2f);
            }
        }
        private void setTarget(UnlockableContent content){
            target = content;
            targetCount = 1;
        }
        private float chance(){
            if(input == null || target == null) return 0f;
            return (float)Values.chance(Values.unit(input) * inputCount, Values.unit(target) * targetCount);
        }
        private int cooldown(){
            return (int)Math.max(0, (cooldownUntil - Time.millis() + 999) / 1000);
        }
        private boolean canUpgrade(){
            return !spinning && !waiting && !pickerOpen && cooldown() <= 0 && input != null && target != null && !Values.blacklisted(input);
        }
        private void click(float mx, float my, boolean alternate){
            if(pickerOpen){
                clickPicker(mx, my);
                return;
            }
            if(inBox(mx, my, WIDTH - 17, 5, 12, 12)){
                close();
                return;
            }
            if(spinning || waiting) return;
            if(inBox(mx, my, 8, 122, 141, 22)){
                if(canUpgrade()){
                    play(clickSound, 1f);
                    carried = null;
                    waiting = true;
                    Net.requestStart(input, inputCount, target, targetCount);
                }
                return;
            }
            for(int i = 0; i < PRESETS.length; i++){
                if(inBox(mx, my, 155 + i * 21, 122, 20, 22)){
                    if(input != null) preset(i);
                    return;
                }
            }
            if(target != null){
                if(inBox(mx, my, 206, AMOUNT_Y, 12, 12)){
                    setCount(targetCount - 1);
                    return;
                }
                if(inBox(mx, my, 260, AMOUNT_Y, 12, 12)){
                    setCount(targetCount + 1);
                    return;
                }
                if(inBox(mx, my, 206, BAR_Y - 4, 66, 13) && maxCount() > 1){
                    setCount(1 + Math.round(Mathf.clamp((mx - 206) / 66f) * (maxCount() - 1)));
                    return;
                }
            }
            if(inBox(mx, my, TARGET_X, TARGET_Y, 18, 18)){
                if(alternate) setTarget(null);
                else openPicker();
                play(clickSound, 1f);
                return;
            }
            if(inBox(mx, my, INPUT_X, INPUT_Y, 18, 18)){
                if(carried != null) place(alternate ? 1 : carriedCount);
                else pickUp(mx, my, alternate);
                return;
            }
            Item item = inventoryAt(mx, my);
            if(carried != null){
                if(item != null || inBox(mx, my, INV_X, INV_Y, 162, 76)) carried = null;
            }else if(item != null){
                if(Core.input.shift() && !Values.blacklisted(item)){
                    input = item;
                    inputCount = 0;
                    inputCount = Math.min(Config.active.stackSize, available(item));
                }else{
                    pickUp(mx, my, alternate);
                }
            }
        }
        private void preset(int index){
            double value = Values.unit(input) * inputCount;
            double wanted = index < 3 ? value * (2 << index) : Config.active.houseEdge * value / (index == 3 ? 0.3 : index == 4 ? 0.5 : 0.7);
            if(wanted <= 0) return;
            UnlockableContent best = null;
            double distance = Double.MAX_VALUE;
            for(UnlockableContent content : Values.catalog()){
                double next = Math.abs(Values.unit(content) - wanted);
                if(next < distance){
                    distance = next;
                    best = content;
                }
            }
            if(best != null){
                setTarget(best);
                play(clickSound, 1f);
            }
        }
        private void openPicker(){
            pickerOpen = true;
            carried = null;
            query = "";
            refilter();
        }
        private void refilter(){
            scrollRow = 0;
            String text = query.trim().toLowerCase(Locale.ROOT);
            filtered.clear();
            for(UnlockableContent content : Values.catalog()){
                if(text.isEmpty() || content.name.contains(text) || Strings.stripColors(content.localizedName).toLowerCase(Locale.ROOT).contains(text)) filtered.add(content);
            }
        }
        private int maxScroll(){
            return Math.max(0, (filtered.size + COLS - 1) / COLS - ROWS);
        }
        private void scroll(int direction){
            if(pickerOpen) scrollRow = Mathf.clamp(scrollRow + direction, 0, maxScroll());
            else invScroll = Mathf.clamp(invScroll + direction, 0, Math.max(0, (inventory().size + 8) / 9 - 4));
        }
        private void clickPicker(float mx, float my){
            if(inBox(mx, my, 14, 24, 260, 14)){
                if(Vars.mobile){
                    TextInput request = new TextInput();
                    request.text = query;
                    request.title = tr("search");
                    request.maxLength = 64;
                    request.accepted = text -> {
                        query = text;
                        refilter();
                    };
                    Core.input.getTextInput(request);
                }
                return;
            }
            int first = scrollRow * COLS;
            for(int i = 0; i < COLS * ROWS && first + i < filtered.size; i++){
                if(inBox(mx, my, GRID_X + i % COLS * CELL, GRID_Y + i / COLS * CELL, CELL, CELL)){
                    setTarget(filtered.get(first + i));
                    play(clickSound, 1f);
                    pickerOpen = false;
                    return;
                }
            }
            if(!inBox(mx, my, 8, 18, 272, 214)) pickerOpen = false;
        }
        void start(Net.Result result){
            waiting = false;
            spinning = spun = true;
            spinStart = Time.millis();
            spinDuration = Math.max(1L, result.ticks * 50L);
            spinChance = result.chance;
            spinWin = result.win;
            spinAngle = 1800f + result.angle;
            lastTick = -1;
            flashUntil = 0;
            pickerOpen = false;
            cooldownUntil = Time.millis() + result.cooldown * 1000L;
        }
        private float progress(){
            return Mathf.clamp((Time.millis() - spinStart) / (float)spinDuration);
        }
        @Override
        public void act(float delta){
            super.act(delta);
            if(Vars.state.isMenu() || Vars.player.team().core() == null){
                if(dialog.isShown()) close();
                return;
            }
            if(configSeen != Config.version){
                configSeen = Config.version;
                if(pickerOpen) refilter();
            }
            if(input != null && !spinning){
                Building core = Vars.player.team().core();
                if(!Net.infinite(Vars.player.team())) inputCount = Math.min(inputCount, core.items.get(input));
                if(inputCount <= 0) input = null;
            }
            if(!spinning) return;
            float progress = progress();
            if(progress >= 1f){
                spinning = false;
                lastWin = spinWin;
                flashUntil = Time.millis() + 1600;
                play(spinWin ? winSound : loseSound, 1f);
                if(spinWin && target instanceof Item item){
                    input = item;
                    inputCount = Math.min(targetCount, Config.active.stackSize);
                }else{
                    input = null;
                    inputCount = 0;
                }
            }else{
                int tick = (int)((Time.millis() - spinStart) / 50);
                int interval = progress < 0.55f ? 2 : progress < 0.85f ? 4 : 7;
                if(tick != lastTick && tick % interval == 0){
                    lastTick = tick;
                    play(tickSound, 1.7f);
                }
            }
        }
        @Override
        public void rect(float rx, float ry, float w, float h, int argb){
            color.argb8888(argb);
            color.a *= parentAlpha;
            Draw.color(color);
            Fill.crect(left + rx * scale, top - (ry + h) * scale, w * scale, h * scale);
        }
        @Override
        public void run(int x1, int y1, int x2, int argb){
            rect(x1, y1, x2 - x1, 1, argb);
        }
        private void text(String text, float tx, float ty, int argb, boolean shadow){
            PixelFont.draw(this, text, tx, ty, 1f, argb, shadow);
        }
        private void centered(String text, float cx, float ty, int argb){
            PixelFont.draw(this, text, (int)(cx - PixelFont.width(text) / 2), ty, 1f, argb, true);
        }
        private float wrapped(String text, float cx, float ty, int width, int argb){
            String line = "";
            for(String word : text.split(" ")){
                String next = line.isEmpty() ? word : line + " " + word;
                if(!line.isEmpty() && PixelFont.width(next) > width){
                    text(line, (int)(cx - PixelFont.width(line) / 2), ty, argb, false);
                    ty += 10;
                    line = word;
                }else{
                    line = next;
                }
            }
            text(line, (int)(cx - PixelFont.width(line) / 2), ty, argb, false);
            return ty + 10;
        }
        private void image(TextureRegion region, float ix, float iy, float w, float h){
            Draw.color(1f, 1f, 1f, parentAlpha);
            Draw.rect(region, left + (ix + w / 2f) * scale, top - (iy + h / 2f) * scale, w * scale, h * scale);
        }
        private void icon(UnlockableContent content, float ix, float iy){
            TextureRegion region = content.uiIcon;
            float ratio = 16f / Math.max(region.width, region.height);
            float w = region.width * ratio, h = region.height * ratio;
            image(region, ix + (16 - w) / 2f, iy + (16 - h) / 2f, w, h);
        }
        private void stack(UnlockableContent content, int count, float ix, float iy){
            icon(content, ix, iy);
            if(count > 1){
                String label = format(count);
                text(label, ix + 17 - PixelFont.width(label), iy + 9, 0xffffffff, true);
            }
        }
        private void button(int bx, int by, int w, int h, String label, int labelColor, boolean gold, boolean active){
            boolean lit = active && inBox(mouseX, mouseY, bx, by, w, h);
            int border = gold ? 0xff6e5416 : 0xff39415a, upper = gold ? 0xffe0b845 : 0xff262c3a, lower = gold ? 0xffb0821f : 0xff1e232e;
            if(lit){
                border = Style.lerp(border, 0xffffffff, 0.35f);
                upper = Style.lerp(upper, 0xffffffff, 0.18f);
                lower = Style.lerp(lower, 0xffffffff, 0.18f);
            }
            if(!active){
                border = 0xff2a2f3c;
                upper = 0xff272c38;
                lower = 0xff20242e;
                labelColor = 0xff5a6172;
            }
            Style.card(this, bx, by, bx + w, by + h, 4, border, upper, lower);
            int chevron = gold ? 12 : 0;
            int tx = bx + (w - PixelFont.width(label) + chevron) / 2, ty = by + (h - 8) / 2;
            text(label, tx, ty, labelColor, false);
            if(gold){
                for(int row = 0; row < 3; row++){
                    for(int part = 0; part < 2; part++){
                        rect(tx - 8 - row, ty + 1 + row + part * 3, 1, 1, labelColor);
                        rect(tx - 8 + row, ty + 1 + row + part * 3, 1, 1, labelColor);
                    }
                }
            }
        }
        private static void bakePanel(){
            Style.Canvas canvas = new Style.Canvas(WIDTH, HEIGHT);
            Style.card(canvas, 0, 0, WIDTH, HEIGHT, 6, Style.ROOT_BORDER, Style.ROOT_TOP, Style.ROOT_BOTTOM);
            for(int cx : new int[]{8, 198}){
                Style.card(canvas, cx, 22, cx + 82, 116, 5, Style.CARD_BORDER, Style.CARD_TOP, Style.CARD_BOTTOM);
                Style.hexGrid(canvas, cx + 2, 24, cx + 80, 114, 9f, Style.HEX);
            }
            Style.slot(canvas, INPUT_X, INPUT_Y);
            Style.slot(canvas, TARGET_X, TARGET_Y);
            for(int i = 0; i < 36; i++) Style.slot(canvas, INV_X + i % 9 * CELL, i < 27 ? INV_Y + i / 9 * CELL : HOTBAR_Y);
            panel = canvas.bake();
        }
        private static void bakeWheel(float sweep){
            if(wheel != null) wheel.texture.dispose();
            Style.Canvas canvas = new Style.Canvas(100, 100);
            Style.arc(canvas, 50, 50, 0, 49, 0, 360, Style.FACE, Style.FACE, false);
            Style.ticks(canvas, 50, 50, 43, 47, 60, 5, Style.ROOT_BORDER, 0xff6b7592);
            Style.arc(canvas, 50, 50, 30, 41, 0, 360, Style.TRACK, Style.TRACK, false);
            Style.arc(canvas, 50, 50, 30, 41, 0, sweep, Style.ZONE_FROM, Style.ZONE_TO, false);
            Style.arc(canvas, 50, 50, 0, 29, 0, 360, Style.FACE, Style.FACE, false);
            wheel = canvas.bake();
        }
        @Override
        public void draw(){
            validate();
            float fit = Math.min(width / (WIDTH + 8f), height / (HEIGHT + 8f));
            scale = fit >= 2f ? (float)Math.floor(fit) : fit;
            left = (int)(x + (width - WIDTH * scale) / 2f);
            top = (int)(y + (height + HEIGHT * scale) / 2f);
            if(panel == null) bakePanel();
            image(panel, 0, 0, WIDTH, HEIGHT);
            drawTitle();
            drawCards();
            drawAmount();
            drawWheel();
            drawInventory();
            if(!pickerOpen){
                boolean ready = !spinning && !waiting;
                String label = cooldown() > 0 ? tr("cooldown", cooldown()) : tr("upgrade");
                button(8, 122, 141, 22, label, 0xff241a03, true, canUpgrade());
                for(int i = 0; i < PRESETS.length; i++) button(155 + i * 21, 122, 20, 22, PRESETS[i], PRESET_COLORS[i], false, ready && input != null);
                drawTooltips();
            }else{
                drawPicker();
            }
            if(carried != null) stack(carried, carriedCount, mouseX - 8, mouseY - 8);
            Draw.color();
        }
        private void drawTitle(){
            String title = tr("title");
            PixelFont.draw(this, title, (int)(144 - PixelFont.width(title) * 0.75f), 6, 1.5f, Style.TEXT, true);
            text("×", WIDTH - 13, 6, inBox(mouseX, mouseY, WIDTH - 17, 5, 12, 12) ? 0xffffffff : Style.DIM, true);
            text(tr("inventory"), INV_X, 150, Style.DIM, false);
        }
        private void drawCards(){
            if(input == null){
                float next = wrapped(tr("pick_input"), 49, 56, 72, Style.TEXT);
                wrapped(tr("pick_input_hint"), 49, next + 3, 72, Style.DIM);
            }else{
                stack(input, inputCount, INPUT_X + 1, INPUT_Y + 1);
                centered(tr("value", format(Values.unit(input) * inputCount)), 49, 60, Style.DIM);
            }
            if(target == null){
                float next = wrapped(tr("pick_target"), 239, 56, 72, Style.TEXT);
                wrapped(tr("pick_target_hint"), 239, next + 3, 72, Style.DIM);
            }else{
                icon(target, TARGET_X + 1, TARGET_Y + 1);
                centered(tr("value", format(Values.unit(target))), 239, 60, Style.DIM);
            }
        }
        private void drawAmount(){
            if(target == null) return;
            int max = maxCount();
            targetCount = Math.min(targetCount, max);
            centered(tr("amount"), 239, AMOUNT_Y - 10, Style.DIM);
            Style.card(this, 206, AMOUNT_Y, 218, AMOUNT_Y + 12, 3, Style.SLOT_BORDER, Style.CARD_TOP, Style.CARD_BOTTOM);
            centered("-", 212, AMOUNT_Y + 2, targetCount > 1 ? Style.TEXT : Style.DIM);
            Style.card(this, 260, AMOUNT_Y, 272, AMOUNT_Y + 12, 3, Style.SLOT_BORDER, Style.CARD_TOP, Style.CARD_BOTTOM);
            centered("+", 266, AMOUNT_Y + 2, targetCount < max ? Style.TEXT : Style.DIM);
            centered(Integer.toString(targetCount), 239, AMOUNT_Y + 2, Style.GOLD);
            Style.rounded(this, 206, BAR_Y, 272, BAR_Y + 5, 2, Style.TRACK, Style.TRACK);
            if(max > 1){
                int filled = 206 + Math.round(66f * (targetCount - 1) / (max - 1));
                Style.rounded(this, 206, BAR_Y, Math.max(208, filled), BAR_Y + 5, 2, Style.ZONE_FROM, Style.ZONE_TO);
                Style.rounded(this, filled - 2, BAR_Y - 2, filled + 2, BAR_Y + 7, 2, Style.GOLD, Style.GOLD);
            }
        }
        private void drawWheel(){
            float shown = !spinning && flashUntil <= Time.millis() ? chance() : spinChance;
            float eased = 1f - (float)Math.pow(1f - progress(), 3);
            float needle = spun ? eased * spinAngle % 360f : 0f;
            float sweep = Math.max(shown * 360f, 1.2f);
            int key = Math.round(sweep * 100f);
            if(key != wheelKey || wheel == null){
                wheelKey = key;
                bakeWheel(sweep);
            }
            image(wheel, WHEEL_CX - 50, WHEEL_CY - 50, 100, 100);
            Style.arc(this, WHEEL_CX, WHEEL_CY, 28, 42, needle - 0.8f, 1.6f, 0xffffffff, 0xffffffff, true);
            Style.pointer(this, WHEEL_CX, WHEEL_CY, 43, 49, needle, 4.5f, Style.GOLD);
            String value = percent(shown);
            PixelFont.draw(this, value, WHEEL_CX - PixelFont.width(value) * 0.7f, WHEEL_CY - 12, 1.4f, Style.chanceColor(shown), true);
            String caption = tr("chance");
            int captionColor = Style.DIM;
            if(spinning){
                caption = tr("spinning");
                captionColor = 0xffffff55;
            }else if(flashUntil > Time.millis()){
                caption = tr(lastWin ? "success" : "failure");
                captionColor = lastWin ? 0xff55ff55 : 0xffff5555;
            }
            centered(caption, WHEEL_CX, WHEEL_CY + 4, captionColor);
        }
        private void drawInventory(){
            Seq<Item> items = inventory();
            invScroll = Mathf.clamp(invScroll, 0, Math.max(0, (items.size + 8) / 9 - 4));
            for(int i = 0; i < 36; i++){
                int index = i + invScroll * 9;
                if(index >= items.size) break;
                int sx = INV_X + i % 9 * CELL, sy = i < 27 ? INV_Y + i / 9 * CELL : HOTBAR_Y;
                if(!pickerOpen && inBox(mouseX, mouseY, sx, sy, CELL, CELL)) rect(sx + 1, sy + 1, 16, 16, 0x40ffffff);
                stack(items.get(index), available(items.get(index)), sx + 1, sy + 1);
            }
        }
        private void drawTooltips(){
            if(carried != null) return;
            if(target != null && inBox(mouseX, mouseY, TARGET_X, TARGET_Y, 18, 18)){
                tooltip(Seq.with(target.localizedName), Seq.with(0xffffffff));
            }else if(input != null && inBox(mouseX, mouseY, INPUT_X, INPUT_Y, 18, 18)){
                tooltip(Seq.with(input.localizedName), Seq.with(0xffffffff));
            }else{
                Item item = inventoryAt(mouseX, mouseY);
                if(item != null) tooltip(Seq.with(item.localizedName, tr("value", format(Values.unit(item)))), Seq.with(0xffffffff, 0xffaaaaaa));
            }
        }
        private void drawPicker(){
            Style.card(this, 8, 18, 280, 232, 5, Style.ROOT_BORDER, Style.FACE, 0xff0d1016);
            Style.card(this, 14, 24, 274, 38, 2, 0xffa0a0a0, 0xff000000, 0xff000000);
            if(query.isEmpty()) text(tr("search"), 18, 27, 0xff555555, true);
            else typed(query + (Time.millis() / 300 % 2 == 0 ? "_" : ""), 18, 27);
            int first = scrollRow * COLS;
            UnlockableContent hovered = null;
            for(int i = 0; i < COLS * ROWS && first + i < filtered.size; i++){
                int cx = GRID_X + i % COLS * CELL, cy = GRID_Y + i / COLS * CELL;
                boolean over = inBox(mouseX, mouseY, cx, cy, CELL, CELL);
                rect(cx, cy, CELL, CELL, over ? 0xff3c4560 : Style.SLOT_BG);
                icon(filtered.get(first + i), cx + 1, cy + 1);
                if(over) hovered = filtered.get(first + i);
            }
            centered(tr("picker_footer", filtered.size, scrollRow + 1, maxScroll() + 1), 144, 218, Style.DIM);
            if(hovered == null) return;
            Seq<String> lines = Seq.with(hovered.localizedName, tr("value", format(Values.unit(hovered))));
            Seq<Integer> colors = Seq.with(0xffffffff, 0xffaaaaaa);
            if(input != null){
                lines.add(tr("estimate", percent(Values.chance(Values.unit(input) * inputCount, Values.unit(hovered)))));
                colors.add(0xff555555);
            }
            tooltip(lines, colors);
        }
        private void typed(String value, float tx, float ty){
            if(PixelFont.supports(value)) text(value, tx, ty, 0xffe0e0e0, true);
            else foreign(value, tx, ty, 0xffe0e0e0);
        }
        private void foreign(String value, float tx, float ty, int argb){
            Font font = Fonts.def;
            float oldX = font.getData().scaleX, oldY = font.getData().scaleY;
            boolean integer = font.usesIntegerPositions();
            font.setUseIntegerPositions(false);
            font.getData().setScale(9f * scale / font.getData().lineHeight * oldY);
            color.argb8888(argb);
            font.setColor(color);
            font.draw(value, left + tx * scale, top - ty * scale);
            font.getData().setScale(oldX, oldY);
            font.setUseIntegerPositions(integer);
            font.setColor(Color.white);
        }
        private int textWidth(String value){
            return PixelFont.supports(value) ? PixelFont.width(value) : value.length() * 6;
        }
        private void tooltip(Seq<String> lines, Seq<Integer> colors){
            int w = 0;
            for(String line : lines) w = Math.max(w, textWidth(Strings.stripColors(line)));
            int h = lines.size * 10;
            float tx = (int)mouseX + 12, ty = (int)mouseY - 12;
            if(tx + w + 4 > WIDTH) tx = Math.max(4, mouseX - 12 - w);
            ty = Mathf.clamp(ty, 4, HEIGHT - h - 4);
            rect(tx - 3, ty - 4, w + 6, h + 8, 0xf0100010);
            rect(tx - 4, ty - 3, w + 8, h + 6, 0xf0100010);
            rect(tx - 3, ty - 3, w + 6, 1, 0x505000ff);
            rect(tx - 3, ty + h + 2, w + 6, 1, 0x5028007f);
            rect(tx - 3, ty - 2, 1, h + 4, 0x503c00bf);
            rect(tx + w + 2, ty - 2, 1, h + 4, 0x503c00bf);
            for(int i = 0; i < lines.size; i++){
                String line = Strings.stripColors(lines.get(i));
                if(PixelFont.supports(line)) text(line, tx, ty + i * 10 + 1, colors.get(i), true);
                else foreign(line, tx, ty + i * 10, colors.get(i));
            }
        }
    }
}
