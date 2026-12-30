package upgrader.ui;
import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.TextureRegion;
import arc.input.KeyCode;
import arc.math.Mathf;
import arc.scene.ui.Dialog;
import arc.struct.Seq;
import arc.util.Strings;
import arc.util.Time;
import mindustry.Vars;
import mindustry.ctype.UnlockableContent;
import mindustry.gen.Unit;
import mindustry.type.Item;
import mindustry.type.UnitType;
import upgrader.Config;
import upgrader.Net;
import upgrader.Stake;
import upgrader.Values;
import java.util.Locale;
public class UpgraderDialog{
    private static final int INPUT_X = 40, INPUT_Y = 34, TARGET_X = 230, TARGET_Y = 34;
    private static final float WHEEL_CX = 144f, WHEEL_CY = 70f;
    private static final int INV_X = 63, INV_Y = 160, HOTBAR_Y = 218;
    private static final int GRID_X = 18, GRID_Y = 58, COLS = 14, ROWS = 8, CELL = 18;
    private static final int AMOUNT_Y = 82, BAR_Y = 100, ASK_X = 54, ASK_Y = 62;
    private static final String[] PRESETS = {"x2", "x4", "x8", "30%", "50%", "70%"};
    private static final int[] PRESET_COLORS = {0xffe6eaf2, 0xffe6eaf2, 0xffe6eaf2, 0xffe85714, 0xfff2c94c, 0xff4cd964};
    private static final int HISTORY_MAX = 12;
    private static TextureRegion cards, wheel;
    private static int wheelKey = -1, cardsTheme = -1, wins, losses, streak;
    private static UnlockableContent betInput, betTarget;
    private static int betInputCount, betTargetCount;
    private static final Seq<History> history = new Seq<>();
    private static class History{
        UnlockableContent content;
        int count;
        boolean win;
    }
    private static String nameOf(UnlockableContent content){
        return Strings.stripColors(content.localizedName);
    }
    private static int hue(float degrees){
        return Color.HSVtoRGB(((degrees % 360f) + 360f) % 360f, 80f, 100f).argb8888();
    }
    private static int tint(int tier, long now){
        return tier >= Values.TOP_TIER ? hue(now / 6f) : Values.tierColor(tier);
    }
    private static int level(int tier){
        return (tier + 1) / 2;
    }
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
    static void play(arc.audio.Sound sound, float pitch){
        if(sound != null) sound.play(0.7f * Core.settings.getInt("sfxvol", 100) / 100f, pitch, 0f);
    }
    static void clickSound(){
        play(clickSound, 1f);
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
    private static class View extends PixelView{
        private UnlockableContent input, target;
        private int inputCount, targetCount = 1;
        boolean waiting;
        long cooldownUntil;
        private boolean spinning, spun, spinWin, lastWin, pickerOpen, unitTab, pickerUnits;
        private long spinStart, spinDuration, flashUntil, endedAt, inputPlaced, targetPlaced, pickerAt, tickAt, lastAct;
        private float spinAngle, spinChance, shownChance;
        private int lastTick, scrollRow, invScroll, configSeen;
        private String query = "";
        private final Seq<UnlockableContent> filtered = new Seq<>();
        private final Seq<UnlockableContent> owned = new Seq<>();
        private final Effects effects = new Effects();
        private final Seq<Fly> flies = new Seq<>();
        private long inputShowAt, dropAt;
        private int winTier;
        private boolean ask, askDrag, almost;
        private UnlockableContent askItem;
        private class Fly{
            UnlockableContent content;
            int count;
            float fromX, fromY, toX, toY;
            long start;
            int duration;
            boolean down;
        }
        private int askValue, askMax;
        private long askAt;
        void reset(){
            input = target = null;
            inputCount = 0;
            flies.clear();
            inputShowAt = dropAt = 0;
            winTier = 0;
            targetCount = 1;
            waiting = spinning = spun = pickerOpen = ask = askDrag = almost = false;
            flashUntil = endedAt = 0;
            shownChance = 0;
            query = "";
            scrollRow = invScroll = 0;
            effects.clear();
        }
        private void close(){
            dialog.hide();
        }
        private int owned(UnlockableContent content){
            return Stake.available(Vars.player.team(), content);
        }
        private int available(UnlockableContent content){
            int count = owned(content);
            if(content == input && !spinning && !waiting) count -= inputCount;
            return Math.max(0, count);
        }
        private void collect(){
            owned.clear();
            if(unitTab){
                for(UnitType unit : Vars.content.units()){
                    if(!Values.blacklisted(unit) && available(unit) > 0) owned.add(unit);
                }
            }else{
                for(Item item : Vars.content.items()){
                    if(available(item) > 0) owned.add(item);
                }
            }
        }
        private UnlockableContent inventoryAt(float mx, float my){
            for(int i = 0; i < 36; i++){
                int index = i + invScroll * 9;
                if(index < owned.size && inBox(mx, my, INV_X + i % 9 * CELL, i < 27 ? INV_Y + i / 9 * CELL : HOTBAR_Y, CELL, CELL)) return owned.get(index);
            }
            return null;
        }
        private float cellX(UnlockableContent content){
            int index = owned.indexOf(content, true) - invScroll * 9;
            if(index < 0 || index >= 36) return INV_X + 81 - 8;
            return INV_X + index % 9 * CELL + 1;
        }
        private float cellY(UnlockableContent content){
            int index = owned.indexOf(content, true) - invScroll * 9;
            if(index < 0 || index >= 36) return INV_Y + 20;
            return (index < 27 ? INV_Y + index / 9 * CELL : HOTBAR_Y) + 1;
        }
        private void fly(UnlockableContent content, int count, float fromX, float fromY, float toX, float toY, boolean down, int duration){
            Fly fly = new Fly();
            fly.content = content;
            fly.count = count;
            fly.fromX = fromX;
            fly.fromY = fromY;
            fly.toX = toX;
            fly.toY = toY;
            fly.down = down;
            fly.duration = duration;
            fly.start = Time.millis();
            flies.add(fly);
        }
        private void giveBack(){
            if(input == null || spinning || waiting) return;
            fly(input, inputCount, INPUT_X + 1, INPUT_Y + 1, cellX(input), cellY(input), true, 520);
            input = null;
            inputCount = 0;
            play(clickSound, 0.7f);
        }
        private void send(UnlockableContent content, int amount){
            if(spinning || waiting || amount < 1) return;
            if(input != null && input != content) giveBack();
            int current = input == null ? 0 : inputCount;
            int moved = Math.min(amount, Values.limit(content) - current);
            if(moved < 1) return;
            fly(content, moved, cellX(content), cellY(content), INPUT_X + 1, INPUT_Y + 1, false, 360);
            input = content;
            inputCount = current + moved;
            inputShowAt = Time.millis() + 340;
            inputPlaced = inputShowAt;
            play(clickSound, 0.8f);
        }
        private void repeat(){
            if(spinning || waiting || betInput == null || betTarget == null || !Values.allowed(betTarget) || Values.blacklisted(betInput)) return;
            if(input != null && input != betInput) giveBack();
            int have = input == betInput ? inputCount : 0;
            int need = Math.min(betInputCount, Values.limit(betInput)) - have;
            if(need > 0) send(betInput, Math.min(need, available(betInput)));
            if(input != betInput) return;
            setTarget(betTarget);
            targetCount = Mathf.clamp(betTargetCount, 1, maxCount());
            if(canUpgrade()) startSpin();
        }
        private void startSpin(){
            play(clickSound, 1f);
            waiting = true;
            betInput = input;
            betInputCount = inputCount;
            betTarget = target;
            betTargetCount = targetCount;
            Net.requestStart(input, inputCount, target, targetCount);
        }
        private int maxCount(){
            return target == null ? 1 : Values.limit(target);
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
            targetPlaced = Time.millis();
        }
        private double inputValue(){
            return input == null ? 0 : Stake.value(Vars.player.team(), input, inputCount);
        }
        private double chance(){
            if(input == null || target == null) return 0;
            return Values.rawChance(input, inputValue(), target, targetCount);
        }
        private int cooldown(){
            return (int)Math.max(0, (cooldownUntil - Time.millis() + 999) / 1000);
        }
        private boolean room(){
            return target == null || Net.clampTarget(Vars.player.team(), target, targetCount, input, inputCount) >= targetCount;
        }
        private boolean canUpgrade(){
            return !spinning && !waiting && !pickerOpen && cooldown() <= 0 && input != null && target != null && room() && Values.playable(chance());
        }
        @Override
        protected void released(float mx, float my){
            if(askDrag){
                askDrag = false;
                return;
            }
        }
        @Override
        protected void swiped(int direction){
            if(ask) return;
            wheel(direction);
        }
        @Override
        protected void wheel(int direction){
            if(ask){
                setAsk(askValue - direction * (Core.input.shift() ? 10 : 1));
                return;
            }
            if(pickerOpen) scrollRow = Mathf.clamp(scrollRow + direction, 0, maxScroll());
            else invScroll = Mathf.clamp(invScroll + direction, 0, Math.max(0, (owned.size + 8) / 9 - 4));
        }
        @Override
        protected boolean key(KeyCode key){
            if(ask){
                if(key == KeyCode.escape || key == KeyCode.back) ask = false;
                else if(key == KeyCode.enter) confirmAsk();
                else if(key == KeyCode.left) setAsk(askValue - 1);
                else if(key == KeyCode.right) setAsk(askValue + 1);
                return true;
            }
            if(key == KeyCode.escape || key == KeyCode.back){
                if(pickerOpen) pickerOpen = false;
                else close();
            }else if(pickerOpen && key == KeyCode.backspace && !query.isEmpty()){
                query = query.substring(0, query.length() - 1);
                refilter();
            }
            return true;
        }
        @Override
        protected boolean typed(char symbol){
            if(pickerOpen && symbol >= 32 && symbol != 127 && query.length() < 64){
                query += symbol;
                refilter();
            }
            return true;
        }
        @Override
        protected void click(float mx, float my, boolean alternate){
            if(ask){
                clickAsk(mx, my);
                return;
            }
            if(pickerOpen){
                clickPicker(mx, my);
                return;
            }
            if(inBox(mx, my, WIDTH - 20, 2, 18, 18)){
                close();
                return;
            }
            if(spinning || waiting) return;
            if(inBox(mx, my, 8, 122, 141, 22)){
                if(canUpgrade()) startSpin();
                return;
            }
            for(int i = 0; i < PRESETS.length; i++){
                if(inBox(mx, my, 155 + i * 21, 122, 20, 22)){
                    if(input != null) preset(i);
                    return;
                }
            }
            for(int i = 0; i < 2; i++){
                if(inBox(mx, my, INV_X + i * 82, 148, 80, 11)){
                    unitTab = i == 1;
                    invScroll = 0;
                    play(clickSound, 1f);
                    return;
                }
            }
            if(target != null){
                if(inBox(mx, my, 204, AMOUNT_Y - 2, 16, 15)){
                    setCount(targetCount - 1);
                    return;
                }
                if(inBox(mx, my, 258, AMOUNT_Y - 2, 16, 15)){
                    setCount(targetCount + 1);
                    return;
                }
                if(inBox(mx, my, 204, BAR_Y - 4, 70, 13)){
                    setCount(1 + Math.round(Mathf.clamp((mx - 206) / 66f) * (maxCount() - 1)));
                    return;
                }
            }
            if(inBox(mx, my, TARGET_X - 2, TARGET_Y - 2, 22, 22)){
                if(alternate) setTarget(null);
                else openPicker();
                play(clickSound, 1f);
                return;
            }
            if(inBox(mx, my, INPUT_X - 2, INPUT_Y - 2, 22, 22)){
                giveBack();
                return;
            }
            if(inBox(mx, my, 233, 150, 47, 40)){
                repeat();
                return;
            }
            UnlockableContent content = inventoryAt(mx, my);
            if(content != null) openAsk(content);
        }
        @Override
        protected void pressed(float mx, float my){
            if(ask && inBox(mx, my, 60, ASK_Y + 52, 168, 14)){
                askDrag = true;
                setAsk(1 + Math.round(Mathf.clamp((mx - 64) / 160f) * (askMax - 1)));
            }
        }
        @Override
        protected void dragging(float mx, float my){
            if(askDrag) setAsk(1 + Math.round(Mathf.clamp((mx - 64) / 160f) * (askMax - 1)));
        }
        private void openAsk(UnlockableContent content){
            if(spinning || waiting || Values.blacklisted(content)) return;
            int max = Math.min(Values.limit(content), available(content));
            if(max < 1) return;
            if(max == 1){
                send(content, 1);
                return;
            }
            ask = true;
            askItem = content;
            askMax = max;
            askValue = max;
            askAt = Time.millis();
            play(clickSound, 1.1f);
        }
        private void setAsk(int value){
            int next = Mathf.clamp(value, 1, askMax);
            if(next != askValue){
                askValue = next;
                play(clickSound, 1.3f);
            }
        }
        private void confirmAsk(){
            ask = false;
            if(available(askItem) < askValue) return;
            send(askItem, askValue);
        }
        private void clickAsk(float mx, float my){
            if(!inBox(mx, my, ASK_X, ASK_Y, 180, 116)){
                ask = false;
                return;
            }
            if(inBox(mx, my, 64, ASK_Y + 28, 22, 18)) setAsk(askValue - 1);
            else if(inBox(mx, my, 202, ASK_Y + 28, 22, 18)) setAsk(askValue + 1);
            else if(inBox(mx, my, 90, ASK_Y + 26, 108, 22)){
                Vars.ui.showTextInput(nameOf(askItem), "", 4, Integer.toString(askValue), true, text -> setAsk(Strings.parseInt(text, askValue)));
            }else if(inBox(mx, my, 60, ASK_Y + 52, 168, 14)) setAsk(1 + Math.round(Mathf.clamp((mx - 64) / 160f) * (askMax - 1)));
            else if(inBox(mx, my, 63, ASK_Y + 72, 36, 16)) setAsk(1);
            else if(inBox(mx, my, 105, ASK_Y + 72, 36, 16)) setAsk(10);
            else if(inBox(mx, my, 147, ASK_Y + 72, 36, 16)) setAsk((askMax + 1) / 2);
            else if(inBox(mx, my, 189, ASK_Y + 72, 36, 16)) setAsk(askMax);
            else if(inBox(mx, my, 62, ASK_Y + 94, 80, 16)) ask = false;
            else if(inBox(mx, my, 146, ASK_Y + 94, 80, 16)) confirmAsk();
        }
        private void preset(int index){
            double value = inputValue();
            if(input == null || value <= 0) return;
            boolean byChance = index >= 3;
            double desired = index == 3 ? 0.3 : index == 4 ? 0.5 : 0.7;
            double wanted = value * (2 << Math.min(index, 2));
            UnlockableContent best = null;
            int bestCount = 1;
            double bestScore = Double.MAX_VALUE;
            for(UnlockableContent content : Values.catalog()){
                if(content == input || !Values.allowed(content)) continue;
                double each = Values.unit(content), factor = Values.tierFactor(input, value, content);
                double raw = byChance ? Config.active.houseEdge * value * factor / (each * desired) : wanted / each;
                int count = Mathf.clamp((int)Math.round(raw), 1, Values.limit(content));
                double chance = Values.rawChance(input, value, content, count);
                if(!Values.playable(chance)) continue;
                double score = byChance ? Math.abs(chance - desired) : Math.abs(each * count - wanted) / wanted + (1 - factor) * 0.5;
                score -= each * count * 1.0E-9;
                if(score < bestScore){
                    bestScore = score;
                    best = content;
                    bestCount = count;
                }
            }
            if(best != null){
                setTarget(best);
                targetCount = bestCount;
                play(clickSound, 1f);
            }
        }
        private void openPicker(){
            pickerOpen = true;
            pickerAt = Time.millis();
            query = "";
            refilter();
        }
        private void refilter(){
            scrollRow = 0;
            String text = query.trim().toLowerCase(Locale.ROOT);
            filtered.clear();
            for(UnlockableContent content : Values.catalog()){
                if((content instanceof UnitType) != pickerUnits || !Values.allowed(content)) continue;
                if(text.isEmpty() || content.name.contains(text) || nameOf(content).toLowerCase(Locale.ROOT).contains(text)) filtered.add(content);
            }
        }
        private int maxScroll(){
            return Math.max(0, (filtered.size + COLS - 1) / COLS - ROWS);
        }
        private void clickPicker(float mx, float my){
            if(inBox(mx, my, 14, 24, 260, 14)){
                if(Vars.mobile){
                    Vars.ui.showTextInput(tr("search"), "", 64, query, false, text -> {
                        query = text;
                        refilter();
                    });
                }
                return;
            }
            for(int i = 0; i < 2; i++){
                if(inBox(mx, my, 14 + i * 131, 41, 129, 14)){
                    pickerUnits = i == 1;
                    pickerAt = Time.millis();
                    refilter();
                    play(clickSound, 1f);
                    return;
                }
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
            flashUntil = endedAt = 0;
            pickerOpen = false;
            cooldownUntil = Time.millis() + result.cooldown * 1000L;
        }
        private float progress(){
            return Mathf.clamp((Time.millis() - spinStart) / (float)spinDuration);
        }
        private float needle(){
            return spun ? (1f - (float)Math.pow(1f - progress(), 3)) * spinAngle : 0f;
        }
        private void finish(){
            spinning = false;
            lastWin = spinWin;
            float landed = spinAngle % 360f, zone = spinChance * 360f;
            almost = !spinWin && Math.min(landed - zone, 360f - landed) < 10f;
            endedAt = Time.millis();
            flashUntil = endedAt + 1800;
            play(spinWin ? winSound : loseSound, 1f);
            winTier = target == null ? 0 : Values.tier(target);
            if(target != null){
                History entry = new History();
                entry.content = target;
                entry.count = targetCount;
                entry.win = spinWin;
                history.insert(0, entry);
                while(history.size > HISTORY_MAX) history.pop();
            }
            if(spinWin){
                wins++;
                streak++;
                int rank = winTier, lvl = level(rank);
                int[] palette = rank >= Values.TOP_TIER ? new int[]{hue(0), hue(60), hue(120), hue(180), hue(240), hue(300)} : rank >= 3 ? new int[]{tint(rank, endedAt), 0xffffffff, Style.GOLD} : new int[]{0xffffe066, Style.GOLD, 0xff4cd964, 0xff55d6ff, 0xffff7ac6, 0xffffffff};
                effects.confetti(WHEEL_CX, WHEEL_CY, 90 + lvl * 30, palette);
                if(rank >= 3) effects.burst(WHEEL_CX, WHEEL_CY, tint(rank, endedAt), 30 + lvl * 12);
                if(rank >= 5) effects.rain(target.uiIcon, 14 + lvl * 6);
                input = target;
                inputCount = Math.min(targetCount, Values.limit(target));
                inputPlaced = endedAt + 450;
                inputShowAt = endedAt + 450;
                dropAt = endedAt + 1600 + lvl * 200;
            }else{
                losses++;
                streak = 0;
                if(almost){
                    double tip = Math.toRadians(spinAngle % 360f);
                    for(int i = 0; i < 14; i++) effects.sparks(WHEEL_CX + (float)Math.sin(tip) * 46f, WHEEL_CY - (float)Math.cos(tip) * 46f, 0xffffaa33);
                }
                if(input != null) effects.shatter(input.uiIcon, INPUT_X + 1, INPUT_Y + 1);
                input = null;
                inputCount = 0;
            }
        }
        @Override
        public void act(float delta){
            super.act(delta);
            if(Vars.state.isMenu() || Vars.player.team().core() == null){
                if(dialog.isShown()) close();
                return;
            }
            float step = Math.min(0.05f, (Time.millis() - lastAct) / 1000f);
            lastAct = Time.millis();
            if(configSeen != Config.version){
                configSeen = Config.version;
                if(pickerOpen) refilter();
            }
            if(target != null && !spinning && !Values.allowed(target)) target = null;
            if(ask && (spinning || waiting || available(askItem) < 1)) ask = false;
            boolean settled = !spinning && !waiting && Time.millis() - endedAt > 1500;
            if(input != null && settled){
                inputCount = Math.min(inputCount, owned(input));
                if(inputCount <= 0) input = null;
            }
            if(dropAt != 0 && Time.millis() >= dropAt && !spinning && !waiting){
                dropAt = 0;
                giveBack();
            }
            float wanted = spinning || flashUntil > Time.millis() ? spinChance : (float)chance();
            shownChance = Mathf.lerp(shownChance, wanted, Math.min(1f, step * 12f));
            if(Math.abs(shownChance - wanted) < 0.0005f) shownChance = wanted;
            if(!spinning) return;
            float progress = progress();
            if(progress >= 1f){
                finish();
                return;
            }
            double angle = Math.toRadians(needle() % 360f);
            effects.sparks(WHEEL_CX + (float)Math.sin(angle) * 46f, WHEEL_CY - (float)Math.cos(angle) * 46f, Style.GOLD);
            int tick = (int)((Time.millis() - spinStart) / 50);
            int interval = progress < 0.55f ? 2 : progress < 0.85f ? 4 : 7;
            if(tick != lastTick && tick % interval == 0){
                lastTick = tick;
                tickAt = Time.millis();
                play(tickSound, 1.7f);
            }
        }
        private static void bakeCards(){
            Style.Canvas canvas = new Style.Canvas(WIDTH, HEIGHT);
            for(int[] box : new int[][]{{5, 57}, {59, 229}, {231, 283}}){
                Style.card(canvas, box[0], 146, box[1], 238, 4, Style.CARD_BORDER, Style.PANEL_TOP, Style.PANEL_BOTTOM);
                Style.hexGrid(canvas, box[0] + 2, 148, box[1] - 2, 236, 9f, Style.HEX);
            }
            for(int cx : new int[]{8, 198}){
                Style.card(canvas, cx, 22, cx + 82, 116, 5, Style.CARD_BORDER, Style.CARD_TOP, Style.CARD_BOTTOM);
                Style.hexGrid(canvas, cx + 2, 24, cx + 80, 114, 9f, Style.HEX);
            }
            Style.slot(canvas, INPUT_X, INPUT_Y);
            Style.slot(canvas, TARGET_X, TARGET_Y);
            for(int i = 0; i < 36; i++) Style.slot(canvas, INV_X + i % 9 * CELL, i < 27 ? INV_Y + i / 9 * CELL : HOTBAR_Y);
            cards = canvas.bake();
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
        protected void paint(){
            long now = Time.millis();
            float since = (now - endedAt) / 1000f;
            boolean shaking = !lastWin && since < 0.5f;
            float rare = lastWin && winTier >= 5 && since < 0.8f ? level(winTier) * 1.4f * (1f - since / 0.8f) : 0f;
            offsetX = shaking ? Mathf.sin(since * 90f) * 5f * (1f - since * 2f) : Mathf.sin(since * 80f) * rare;
            offsetY = shaking ? Mathf.cos(since * 70f) * 3f * (1f - since * 2f) : Mathf.cos(since * 65f) * rare * 0.6f;
            if(cards == null || cardsTheme != Style.themeId){
                cardsTheme = Style.themeId;
                wheelKey = -1;
                bakeCards();
            }
            collect();
            panel();
            image(cards, 0, 0, WIDTH, HEIGHT);
            drawAmbient(now);
            drawRays(now, since);
            drawTitle();
            drawCards(now);
            drawAmount();
            drawWheel(now);
            drawInventory(now);
            drawHistory(now);
            drawSide(now);
            if(!pickerOpen) drawButtons(now);
            float flashTime = lastWin && winTier >= 5 ? 0.9f : 0.6f;
            if(since < flashTime){
                int flash = lastWin ? (winTier < 2 ? Style.GOLD : tint(winTier, now)) & 0xffffff | (winTier >= 5 ? 0x88000000 : 0x66000000) : 0x66ff2d2d;
                rect(2, 2, WIDTH - 4, HEIGHT - 4, fade(flash, 1f - since / flashTime));
            }
            if(lastWin && since < 0.9f){
                int ringColor = winTier < 2 ? Style.GOLD : tint(winTier, now);
                for(int ring = 0; ring < (winTier >= 5 ? 5 : 3); ring++){
                    float t = since / 0.9f - ring * 0.12f;
                    if(t <= 0) continue;
                    for(int i = 0; i < 48; i++){
                        float angle = i * 7.5f + ring * 3f, r = 45f + t * 110f;
                        float px = WHEEL_CX + Mathf.cosDeg(angle) * r, py = WHEEL_CY + Mathf.sinDeg(angle) * r;
                        if(inBox(px, py, 2, 2, WIDTH - 4, HEIGHT - 4)) rect(px, py, 2, 2, fade(ringColor, 1f - t));
                    }
                }
                if(since < 0.45f && input != null){
                    float t = since / 0.45f, e = t * t * (3f - 2f * t);
                    float px = Mathf.lerp(WHEEL_CX - 8, INPUT_X + 1, e), py = Mathf.lerp(WHEEL_CY - 8, INPUT_Y + 1, e) - Mathf.sin(t * Mathf.PI) * 40f;
                    float size = 16f + Mathf.sin(t * Mathf.PI) * 16f;
                    icon(input.uiIcon, px - (size - 16) / 2f, py - (size - 16) / 2f, size, 1f);
                }
            }
            drawFlies(now);
            effects.draw(this);
            if(pickerOpen) drawPicker(now);
            else if(!ask) drawTooltips();
            if(ask) drawAsk(now);
        }
        private void drawAmbient(long now){
            for(int cx : new int[]{8, 198}){
                float y = 24 + (now / 30 + cx) % 88;
                rect(cx + 2, y, 78, 2, fade(Style.GOLD, 0.08f));
                rect(cx + 2, y + 2, 78, 1, fade(Style.GOLD, 0.04f));
                for(int i = 0; i < 5; i++){
                    float t = ((now / 2200f) + i * 0.2f) % 1f;
                    rect(cx + 8 + (i * 37) % 66, 112 - t * 84, 1, 1, fade(Style.GOLD, 0.5f * Mathf.sin(t * Mathf.PI)));
                }
            }
        }
        private void drawTitle(){
            String title = tr("title");
            float size = Math.min(1.5f, 240f / Math.max(1f, textWidth(title)));
            text(title, (float)Math.floor(144 - textWidth(title) * size / 2f), 6, size, Style.TEXT, true);
            text("×", WIDTH - 13, 6, hover(WIDTH - 20, 2, 18, 18) ? 0xffffffff : Style.DIM, true);
        }
        private float bounce(long since){
            float t = (Time.millis() - since) / 300f;
            return t < 0 || t >= 1 ? 1f : 1f + Mathf.sin(t * Mathf.PI) * 0.45f;
        }
        private void stack(UnlockableContent content, int count, float ix, float iy, float size){
            icon(content.uiIcon, ix - (size - 16) / 2f, iy - (size - 16) / 2f, size, 1f);
            if(count > 1) count(count, ix + 16, iy + 16);
        }
        private void drawCards(long now){
            float bob = Mathf.sin(now / 350f);
            if(input == null){
                block(tr("pick_input"), tr("pick_input_hint"), 49, 56, 74, 58);
            }else{
                aura(input, INPUT_X, INPUT_Y, 1, now);
                if(now >= inputShowAt) stack(input, inputCount, INPUT_X + 1, INPUT_Y + 1 + bob * 0.7f, 16f * bounce(inputPlaced));
                sparkle(input, INPUT_X, INPUT_Y, now);
                centered(nameOf(input), 49, 57, 76, nameColor(input, now));
                centered(tr("value", format(inputValue())), 49, 68, 76, Style.DIM);
            }
            if(target == null){
                block(tr("pick_target"), tr("pick_target_hint"), 239, 56, 74, 58);
                if(input != null) glow(TARGET_X, TARGET_Y, now);
            }else{
                aura(target, TARGET_X, TARGET_Y, 1, now);
                stack(target, 1, TARGET_X + 1, TARGET_Y + 1 - bob * 0.7f, 16f * bounce(targetPlaced));
                sparkle(target, TARGET_X, TARGET_Y, now);
                centered(nameOf(target), 239, 56, 76, nameColor(target, now));
                centered(tr("value", format(Values.unit(target) * targetCount)), 239, 66, 76, Style.DIM);
            }
        }
        private void aura(UnlockableContent content, int x, int y, int pad, long now){
            int rank = Values.tier(content), tier = level(rank);
            if(tier == 0) return;
            int color = tint(rank, now), size = 18 + pad * 2, left = x - pad, top = y - pad, edge = size - 1;
            float pulse = 0.5f + 0.5f * Mathf.sin(now / 260f + x * 0.37f + y * 0.21f);
            rect(x, y, 18, 18, fade(color, 0.05f + 0.03f * tier + 0.05f * pulse));
            if(tier >= 3){
                rect(x + 1, y + 1, 16, 2, fade(color, 0.10f + 0.12f * pulse));
                rect(x + 1, y + 15, 16, 2, fade(color, 0.10f + 0.12f * (1f - pulse)));
            }
            if(pad > 0 && tier >= 2){
                int halo = fade(color, 0.10f + 0.10f * pulse);
                rect(left - 1, top - 1, size + 2, 1, halo);
                rect(left - 1, top + size, size + 2, 1, halo);
                rect(left - 1, top, 1, size, halo);
                rect(left + size, top, 1, size, halo);
            }
            int line = fade(color, 0.35f + 0.10f * tier * 0.5f + 0.25f * pulse);
            rect(left, top, size, 1, line);
            rect(left, top + edge, size, 1, line);
            rect(left, top + 1, 1, size - 2, line);
            rect(left + edge, top + 1, 1, size - 2, line);
            int sparks = tier >= 2 ? tier : 0, length = edge * 4;
            for(int n = 0; n < sparks; n++){
                int head = (int)((now / (tier >= 4 ? 14 : 22) + n * length / sparks) % length);
                for(int k = 0; k < 4; k++){
                    int p = (head - k + length) % length;
                    int px = p < edge ? left + p : p < edge * 2 ? left + edge : p < edge * 3 ? left + edge - (p - edge * 2) : left;
                    int py = p < edge ? top : p < edge * 2 ? top + (p - edge) : p < edge * 3 ? top + edge : top + edge - (p - edge * 3);
                    rect(px, py, 1, 1, fade(0xffffffff & color | 0xff000000, 1f - k * 0.26f));
                }
            }
        }
        private void sparkle(UnlockableContent content, int x, int y, long now){
            int rank = Values.tier(content), tier = level(rank);
            if(tier < 3) return;
            int color = tint(rank, now);
            for(int n = 0; n < tier - 1; n++){
                long phase = (now + n * 397L + x * 13L + y * 29L) % 1400;
                if(phase > 520) continue;
                float t = phase / 520f, a = Mathf.sin(t * Mathf.PI);
                int px = x + 2 + (int)((n * 7 + x * 3 + y) % 13), py = y + 2 + (int)((n * 5 + y * 3 + x) % 13);
                rect(px, py, 1, 1, fade(0xffffffff, a));
                if(a > 0.5f){
                    rect(px - 1, py, 3, 1, fade(color, a * 0.8f));
                    rect(px, py - 1, 1, 3, fade(color, a * 0.8f));
                }
            }
            if(tier >= 4){
                for(int n = 0; n < 3; n++){
                    long phase = (now / 3 + n * 211L + x * 7L) % 70;
                    int py = y + 16 - (int)(phase / 5), px = x + 3 + n * 5 + (int)(Mathf.sin(now / 200f + n + x) * 1.4f);
                    rect(px, py, 1, 1, fade(color, 1f - phase / 70f));
                }
            }
        }
        private void drawAsk(long now){
            float t = Mathf.clamp((now - askAt) / 180f);
            float saved = alpha;
            alpha = saved * t;
            rect(2, 2, WIDTH - 4, HEIGHT - 4, 0xa0000000);
            Style.card(this, ASK_X, ASK_Y, ASK_X + 180, ASK_Y + 116, 5, Style.GOLD, Style.CARD_TOP, Style.CARD_BOTTOM);
            Style.hexGrid(this, ASK_X + 2, ASK_Y + 2, ASK_X + 178, ASK_Y + 114, 9f, 0x142ecb9e);
            icon(askItem.uiIcon, ASK_X + 8, ASK_Y + 7, 16, 1f);
            fitted(nameOf(askItem), ASK_X + 28, ASK_Y + 6, 140, Style.TEXT, true);
            fitted(tr("ask.available", askMax), ASK_X + 28, ASK_Y + 15, 140, Style.DIM, false);
            button(64, ASK_Y + 28, 22, 18, "-", Style.TEXT, false, askValue > 1);
            button(202, ASK_Y + 28, 22, 18, "+", Style.TEXT, false, askValue < askMax);
            String number = Integer.toString(askValue);
            float pop = 2f + Math.max(0f, 0.35f - (now - askAt) / 600f);
            text(number, 144 - textWidth(number) * pop / 2f, ASK_Y + 29, pop, Style.GOLD, true);
            Style.rounded(this, 64, ASK_Y + 56, 224, ASK_Y + 61, 2, Style.TRACK, Style.TRACK);
            int filled = 64 + (askMax > 1 ? Math.round(160f * (askValue - 1) / (askMax - 1)) : 160);
            Style.rounded(this, 64, ASK_Y + 56, Math.max(66, filled), ASK_Y + 61, 2, Style.ZONE_FROM, Style.ZONE_TO);
            Style.rounded(this, filled - 2, ASK_Y + 54, filled + 2, ASK_Y + 63, 2, Style.GOLD, Style.GOLD);
            button(63, ASK_Y + 72, 36, 16, "1", Style.TEXT, askValue == 1, true);
            button(105, ASK_Y + 72, 36, 16, "10", Style.TEXT, askValue == 10, askMax >= 10);
            button(147, ASK_Y + 72, 36, 16, "50%", Style.TEXT, askValue == (askMax + 1) / 2, true);
            button(189, ASK_Y + 72, 36, 16, tr("ask.max"), Style.TEXT, askValue == askMax, true);
            button(62, ASK_Y + 94, 80, 16, tr("ask.cancel"), Style.TEXT, false, true);
            boolean lit = hover(146, ASK_Y + 94, 80, 16);
            Style.card(this, 146, ASK_Y + 94, 226, ASK_Y + 110, 3, Style.ACTION_BORDER, Style.lerp(Style.ACTION_TOP, 0xffffffff, lit ? 0.25f : 0f), Style.lerp(Style.ACTION_BOTTOM, 0xffffffff, lit ? 0.2f : 0f));
            text(tr("ask.take"), (float)Math.floor(186 - textWidth(tr("ask.take")) / 2f), ASK_Y + 98, 1f, Style.ACTION_TEXT, false);
            alpha = saved;
        }
        private void glow(int x, int y, long now){
            int color = fade(Style.GOLD, 0.35f + 0.35f * Mathf.sin(now / 180f));
            rect(x - 2, y - 2, 22, 1, color);
            rect(x - 2, y + 19, 22, 1, color);
            rect(x - 2, y - 1, 1, 20, color);
            rect(x + 19, y - 1, 1, 20, color);
        }
        private void drawAmount(){
            if(target == null) return;
            int max = maxCount();
            targetCount = Mathf.clamp(targetCount, 1, max);
            button(206, AMOUNT_Y - 1, 13, 13, "-", Style.TEXT, false, targetCount > 1);
            button(259, AMOUNT_Y - 1, 13, 13, "+", Style.TEXT, false, targetCount < max);
            centered(Integer.toString(targetCount), 239, AMOUNT_Y + 2, 36, Style.GOLD);
            Style.rounded(this, 206, BAR_Y, 272, BAR_Y + 5, 2, Style.TRACK, Style.TRACK);
            int filled = 206 + (max > 1 ? Math.round(66f * (targetCount - 1) / (max - 1)) : 66);
            Style.rounded(this, 206, BAR_Y, Math.max(208, filled), BAR_Y + 5, 2, Style.ZONE_FROM, Style.ZONE_TO);
            Style.rounded(this, filled - 2, BAR_Y - 2, filled + 2, BAR_Y + 7, 2, Style.GOLD, Style.GOLD);
        }
        private void drawWheel(long now){
            float needle = needle() % 360f;
            float sweep = Math.max(shownChance * 360f, 1.2f);
            int key = Math.round(sweep * 4f);
            if(key != wheelKey || wheel == null){
                wheelKey = key;
                bakeWheel(sweep);
            }
            image(wheel, WHEEL_CX - 50, WHEEL_CY - 50, 100, 100);
            int halo = Style.chanceColor(shownChance);
            float pulse = 0.5f + 0.5f * Mathf.sin(now / 320f);
            float boost = spinning ? 1f : Math.max(0f, 1f - (now - endedAt) / 900f);
            Style.arc(this, WHEEL_CX, WHEEL_CY, 50f, 52.5f + boost * 2f, 0, 360, fade(halo, 0.25f + 0.3f * pulse + 0.3f * boost), fade(halo, 0.25f + 0.3f * pulse + 0.3f * boost), true);
            if(!spinning){
                for(int i = 0; i < 3; i++){
                    float angle = now / 14f + i * 120f;
                    rect(WHEEL_CX + Mathf.cosDeg(angle) * 49f, WHEEL_CY + Mathf.sinDeg(angle) * 49f, 2, 2, fade(Style.GOLD, 0.56f));
                }
            }else{
                float speed = 1f - progress();
                for(int i = 5; i > 0; i--){
                    Style.arc(this, WHEEL_CX, WHEEL_CY, 30, 41, needle - i * 14f * speed, 14f * speed, fade(0x60ffffff, 1f - i / 6f), fade(0x60ffffff, 1f - i / 6f), false);
                }
            }
            float kick = spinning ? Math.max(0f, 1f - (now - tickAt) / 90f) * 3f : 0f;
            Style.arc(this, WHEEL_CX, WHEEL_CY, 28, 42, needle - 0.8f, 1.6f, 0xffffffff, 0xffffffff, true);
            Style.pointer(this, WHEEL_CX, WHEEL_CY, 43 - kick, 49, needle, 4.5f, Style.GOLD);
            String value = percent(shownChance);
            float size = 1.4f * (now - endedAt < 300 ? 1f + Mathf.sin((now - endedAt) / 300f * Mathf.PI) * 0.3f : 1f);
            boolean low = input != null && target != null && !Values.playable(chance());
            text(value, WHEEL_CX - textWidth(value) * size / 2f, WHEEL_CY - 12, size, Style.chanceColor(shownChance), true);
            String caption = tr("chance");
            int captionColor = Style.DIM;
            if(spinning){
                caption = tr("spinning");
                captionColor = 0xffffff55;
            }else if(flashUntil > now){
                caption = tr(lastWin ? "success" : almost ? "almost" : "failure");
                captionColor = lastWin ? 0xff55ff55 : almost ? 0xffffaa33 : 0xffff5555;
            }else if(low){
                caption = tr("too_low");
                captionColor = 0xffff5555;
            }else if(!room()){
                caption = tr("unit_cap");
                captionColor = 0xffff5555;
            }
            centered(caption, WHEEL_CX, WHEEL_CY + 4, 54, captionColor);
        }
        private void drawButtons(long now){
            boolean active = canUpgrade();
            boolean lit = active && hover(8, 122, 141, 22);
            if(active){
                float pulse = 0.25f + 0.2f * Mathf.sin(now / 220f);
                Style.rounded(this, 6, 120, 151, 146, 5, fade(Style.GOLD, pulse), fade(Style.GOLD, pulse));
                Style.card(this, 8, 122, 149, 144, 4, Style.ACTION_BORDER, Style.lerp(Style.ACTION_TOP, 0xffffffff, lit ? 0.25f : 0f), Style.lerp(Style.ACTION_BOTTOM, 0xffffffff, lit ? 0.2f : 0f));
                float shine = (now % 2200) / 2200f * 220f - 30f;
                for(int row = 0; row < 20; row++){
                    float from = Math.max(10f, 8 + shine - row * 0.6f), to = Math.min(147f, 8 + shine - row * 0.6f + 14f);
                    if(to > from) rect(from, 123 + row, to - from, 1, 0x50ffffff);
                }
            }else{
                Style.card(this, 8, 122, 149, 144, 4, 0xff2a2f3c, 0xff272b38, 0xff20232e);
            }
            String label = cooldown() > 0 ? tr("cooldown", cooldown()) : tr("upgrade");
            int labelColor = active ? Style.ACTION_TEXT : 0xff5a6172;
            float size = Math.min(1f, 120f / Math.max(1f, textWidth(label)));
            float tx = 8 + (141 - textWidth(label) * size + 12) / 2f;
            text(label, tx, 129, size, labelColor, false);
            float hop = active ? Math.abs(Mathf.sin(now / 250f)) * 2f : 0f;
            for(int row = 0; row < 3; row++){
                for(int part = 0; part < 2; part++){
                    rect(tx - 8 - row, 130 - hop + row + part * 3, 1, 1, labelColor);
                    rect(tx - 8 + row, 130 - hop + row + part * 3, 1, 1, labelColor);
                }
            }
            for(int i = 0; i < PRESETS.length; i++) button(155 + i * 21, 122, 20, 22, PRESETS[i], PRESET_COLORS[i], false, !spinning && !waiting && input != null);
        }
        private int nameColor(UnlockableContent content, long now){
            int rank = Values.tier(content);
            return rank == 0 ? Style.TEXT : tint(rank, now);
        }
        private void drawRays(long now, float since){
            if(!lastWin || winTier < 5 || since > 1.6f) return;
            int color = tint(winTier, now);
            float fadeOut = 1f - since / 1.6f;
            for(int i = 0; i < 12; i++){
                float angle = i * 30f + now / 16f, half = 4f;
                float[] xs = {WHEEL_CX, WHEEL_CX + Mathf.cosDeg(angle - half) * 170f, WHEEL_CX + Mathf.cosDeg(angle + half) * 170f};
                float[] ys = {WHEEL_CY, WHEEL_CY + Mathf.sinDeg(angle - half) * 170f, WHEEL_CY + Mathf.sinDeg(angle + half) * 170f};
                Style.quad(this, new float[]{xs[0], xs[1], xs[2], xs[0]}, new float[]{ys[0], ys[1], ys[2], ys[0]}, fade(color, 0.13f * fadeOut), false);
            }
        }
        private void drawFlies(long now){
            for(int i = flies.size - 1; i >= 0; i--){
                Fly fly = flies.get(i);
                float t = (now - fly.start) / (float)fly.duration;
                if(t >= 1f){
                    flies.remove(i);
                    int color = tint(Values.tier(fly.content), now);
                    for(int k = 0; k < 4; k++) effects.sparks(fly.toX + 8, fly.toY + 8, color);
                    if(fly.down) play(clickSound, 1.5f);
                    continue;
                }
                for(int k = 3; k >= 0; k--){
                    float u = Math.max(0f, t - k * 0.05f);
                    float e = fly.down ? u * u : 1f - (1f - u) * (1f - u);
                    float px = Mathf.lerp(fly.fromX, fly.toX, e), py = Mathf.lerp(fly.fromY, fly.toY, e) - Mathf.sin(u * Mathf.PI) * (fly.down ? 16f : 26f);
                    float size = fly.down ? 16f * (1f - 0.3f * e) : 16f * (0.7f + 0.3f * e);
                    icon(fly.content.uiIcon, px - (size - 16) / 2f, py - (size - 16) / 2f, size, k == 0 ? 1f : 0.22f / k);
                    if(k == 0 && fly.count > 1) count(fly.count, px + 16, py + 16);
                }
            }
        }
        private void tab(int x, String label, boolean selected, int number){
            boolean lit = !pickerOpen && hover(x, 148, 80, 11);
            Style.card(this, x, 148, x + 80, 159, 3, selected ? Style.GOLD : Style.CARD_BORDER, selected ? Style.lerp(Style.PANEL_TOP, Style.GOLD, 0.25f) : Style.lerp(Style.PANEL_TOP, 0xffffffff, lit ? 0.12f : 0f), selected ? Style.lerp(Style.PANEL_BOTTOM, Style.GOLD, 0.1f) : Style.PANEL_BOTTOM);
            fitted(label, x + 5, 151, 52, selected ? Style.TEXT : Style.DIM, false);
            if(number > 0) text(compact(number), x + 76 - textWidth(compact(number)), 151, selected ? Style.GOLD : Style.DIM, false);
        }
        private void drawInventory(long now){
            int itemsOwned = 0, unitsOwned = 0;
            for(Item item : Vars.content.items()) if(available(item) > 0) itemsOwned++;
            for(UnitType unit : Vars.content.units()) if(!Values.blacklisted(unit) && available(unit) > 0) unitsOwned++;
            tab(INV_X, tr("tab.items"), !unitTab, itemsOwned);
            tab(INV_X + 82, tr("tab.units"), unitTab, unitsOwned);
            int rows = (owned.size + 8) / 9;
            invScroll = Mathf.clamp(invScroll, 0, Math.max(0, rows - 4));
            rect(INV_X, 216, 162, 1, fade(Style.GOLD, 0.35f));
            if(rows > 4){
                float track = 74f, thumb = Math.max(10f, track * 4f / rows), at = (track - thumb) * invScroll / Math.max(1, rows - 4);
                Style.rounded(this, 227, 160, 229, 234, 1, Style.TRACK, Style.TRACK);
                Style.rounded(this, 227, 160 + (int)at, 229, 160 + (int)(at + thumb), 1, Style.GOLD, Style.GOLD);
            }
            for(int i = 0; i < 36; i++){
                int index = i + invScroll * 9;
                if(index >= owned.size) break;
                int sx = INV_X + i % 9 * CELL, sy = i < 27 ? INV_Y + i / 9 * CELL : HOTBAR_Y;
                boolean over = !pickerOpen && hover(sx, sy, CELL, CELL);
                UnlockableContent content = owned.get(index);
                aura(content, sx, sy, 0, now);
                if(over) rect(sx + 1, sy + 1, 16, 16, 0x40ffffff);
                icon(content.uiIcon, sx + 1, sy + (over ? 0 : 1), 16, 1f);
                sparkle(content, sx, sy, now);
                count(available(content), sx + 17, sy + 17);
            }
            if(owned.isEmpty()) centered(tr(unitTab ? "no_units" : "no_items"), INV_X + 81, 186, 156, Style.DIM);
        }
        private History historyAt(float mx, float my){
            for(int i = 0; i < history.size; i++){
                if(inBox(mx, my, 8 + i % 3 * 16, 162 + i / 3 * 16, 15, 15)) return history.get(i);
            }
            return null;
        }
        private void drawHistory(long now){
            centered(tr("history"), 31, 150, 50, Style.DIM);
            for(int i = 0; i < HISTORY_MAX; i++){
                int hx = 8 + i % 3 * 16, hy = 162 + i / 3 * 16;
                rect(hx - 1, hy - 1, 17, 17, Style.SLOT_BORDER);
                rect(hx, hy, 15, 15, Style.SLOT_BG);
                if(i >= history.size) continue;
                History entry = history.get(i);
                int mark = entry.win ? 0xff4cd964 : 0xffe85050;
                float fresh = i == 0 && now - endedAt < 1500 && endedAt > 0 ? 0.5f + 0.5f * Mathf.sin(now / 90f) : 0f;
                rect(hx, hy, 15, 15, fade(mark, 0.10f + 0.25f * fresh));
                rect(hx, hy + 14, 15, 1, mark);
                icon(entry.content.uiIcon, hx + 1, hy, 13, entry.win ? 1f : 0.55f);
                if(entry.count > 1) count(entry.count, hx + 15, hy + 15);
            }
            String record = "+" + wins + " -" + losses;
            centered(record, 31, 228, 50, Style.DIM);
        }
        private boolean repeatReady(){
            return betInput != null && betTarget != null && !spinning && !waiting && Values.allowed(betTarget) && !Values.blacklisted(betInput) && (available(betInput) > 0 || input == betInput);
        }
        private void drawSide(long now){
            boolean ready = repeatReady(), lit = ready && hover(233, 150, 47, 40);
            if(ready){
                float pulse = 0.2f + 0.15f * Mathf.sin(now / 260f);
                Style.rounded(this, 231, 148, 282, 192, 5, fade(Style.GOLD, pulse), fade(Style.GOLD, pulse));
                Style.card(this, 233, 150, 280, 190, 4, Style.ACTION_BORDER, Style.lerp(Style.ACTION_TOP, 0xffffffff, lit ? 0.25f : 0f), Style.lerp(Style.ACTION_BOTTOM, 0xffffffff, lit ? 0.2f : 0f));
            }else{
                Style.card(this, 233, 150, 280, 190, 4, 0xff2a2f3c, 0xff272b38, 0xff20232e);
            }
            int ink = ready ? Style.ACTION_TEXT : 0xff5a6172;
            centered(tr("repeat"), 256, 155, 43, ink);
            if(betInput != null && betTarget != null){
                float fade = ready ? 1f : 0.35f;
                icon(betInput.uiIcon, 237, 169, 16, fade);
                icon(betTarget.uiIcon, 262, 169, 16, fade);
                for(int row = 0; row < 3; row++){
                    rect(255 + row, 174 + row, 1, 1, ink);
                    rect(255 + row, 178 - row, 1, 1, ink);
                }
                rect(255, 176, 4, 1, ink);
            }
            centered(tr("streak"), 256, 199, 46, Style.DIM);
            String number = Integer.toString(streak);
            float size = Math.min(2f, 44f / Math.max(1f, textWidth(number)));
            float bump = streak > 0 && now - endedAt < 400 && lastWin ? 1f + Mathf.sin((now - endedAt) / 400f * Mathf.PI) * 0.4f : 1f;
            text(number, 256 - textWidth(number) * size * bump / 2f, 210, size * bump, streak >= 3 ? tint(Math.min(Values.TOP_TIER, 3 + streak / 2), now) : Style.GOLD, true);
            if(history.size > 0) centered(tr("total", wins + losses), 256, 228, 46, Style.DIM);
        }
        private void drawTooltips(){
            UnlockableContent shown = null;
            if(target != null && hover(TARGET_X, TARGET_Y, 18, 18)) shown = target;
            else if(input != null && hover(INPUT_X, INPUT_Y, 18, 18)) shown = input;
            else shown = inventoryAt(mouseX, mouseY);
            History past = shown == null ? historyAt(mouseX, mouseY) : null;
            if(past != null){
                tooltip(Seq.with(nameOf(past.content) + (past.count > 1 ? " x" + past.count : ""), tr(past.win ? "history.win" : "history.lose")), Seq.with(nameColor(past.content, Time.millis()), past.win ? 0xff55ff55 : 0xffff5555));
                return;
            }
            if(shown != null) tooltip(Seq.with(nameOf(shown), tr("value", format(Values.unit(shown)))), Seq.with(nameColor(shown, Time.millis()), 0xffaaaaaa));
        }
        private void drawPicker(long now){
            Style.card(this, 8, 18, 280, 232, 5, Style.ROOT_BORDER, Style.FACE, 0xff0d0f16);
            Style.card(this, 14, 24, 274, 38, 2, 0xffa0a0a0, 0xff000000, 0xff000000);
            if(query.isEmpty()) text(tr("search"), 18, 27, 0xff555555, true);
            else fitted(query + (now / 300 % 2 == 0 ? "_" : ""), 18, 27, 250, 0xffe0e0e0, true);
            button(14, 41, 129, 14, tr("tab.items"), Style.TEXT, !pickerUnits, true);
            button(145, 41, 129, 14, tr("tab.units"), Style.TEXT, pickerUnits, true);
            int first = scrollRow * COLS;
            UnlockableContent hovered = null;
            for(int i = 0; i < COLS * ROWS && first + i < filtered.size; i++){
                int cx = GRID_X + i % COLS * CELL, cy = GRID_Y + i / COLS * CELL;
                boolean over = hover(cx, cy, CELL, CELL);
                float t = Mathf.clamp((now - pickerAt - (i % COLS + i / COLS) * 14f) / 180f);
                if(t <= 0) continue;
                UnlockableContent content = filtered.get(first + i);
                rect(cx, cy, CELL, CELL, over ? 0xff3c4460 : Style.SLOT_BG);
                float size = 16f * backOut(t) * (over ? 1.15f : 1f);
                if(t >= 1f) aura(content, cx, cy, 0, now);
                icon(content.uiIcon, cx + 9 - size / 2f, cy + 9 - size / 2f, size, t);
                if(t >= 1f) sparkle(content, cx, cy, now);
                if(content instanceof UnitType unit && unit.naval) rect(cx + 14, cy + 2, 2, 2, 0xff55aaff);
                if(over) hovered = content;
            }
            if(filtered.isEmpty()) centered(tr("nothing"), 144, 110, 250, Style.DIM);
            centered(tr("picker_footer", filtered.size, scrollRow + 1, maxScroll() + 1), 144, 218, 260, Style.DIM);
            if(hovered == null) return;
            Seq<String> lines = Seq.with(nameOf(hovered), tr("value", format(Values.unit(hovered))));
            Seq<Integer> colors = Seq.with(nameColor(hovered, Time.millis()), 0xffaaaaaa);
            if(input != null){
                lines.add(tr("estimate", percent(Values.rawChance(input, inputValue(), hovered, 1))));
                colors.add(0xff55ff55);
            }
            tooltip(lines, colors);
        }
    }
}
