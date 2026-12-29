package upgrader.ui;
import arc.Core;
import arc.input.KeyCode;
import arc.math.Mathf;
import arc.scene.ui.Dialog;
import arc.struct.Seq;
import arc.util.Strings;
import arc.util.Time;
import mindustry.Vars;
import mindustry.ctype.UnlockableContent;
import mindustry.type.Item;
import mindustry.type.UnitType;
import upgrader.Config;
import upgrader.Net;
import upgrader.Values;
import java.util.Locale;
public class ConfigDialog{
    private static final String[] TABS = {"game", "balance", "prices"};
    private static final String[] GAME = {"item_limit", "unit_limit", "spin_ticks", "attempt_limit", "attempt_window"};
    private static final String[] BALANCE = {"house_edge", "min_chance", "max_chance", "global_multiplier", "unit_multiplier", "craft_multiplier", "tier_gap"};
    private static final int ROWS = 7;
    public static void open(){
        open(null);
    }
    public static void open(Runnable closed){
        Dialog dialog = new Dialog();
        View view = new View(dialog);
        dialog.clearChildren();
        dialog.setFillParent(true);
        dialog.add(view).grow();
        if(closed != null) dialog.hidden(closed);
        dialog.show();
        Core.scene.setKeyboardFocus(view);
        Core.scene.setScrollFocus(view);
    }
    private static String tr(String key, Object... args){
        return args.length == 0 ? Core.bundle.get("upgrader.config." + key) : Core.bundle.format("upgrader.config." + key, args);
    }
    private static String exact(double value){
        double rounded = Math.round(value * 1000.0) / 1000.0;
        return rounded == Math.rint(rounded) ? Long.toString((long)rounded) : Double.toString(rounded);
    }
    private static class View extends PixelView{
        private final Dialog dialog;
        private Config draft;
        private int tab, scroll, filter, seen, sliding = -1;
        private long tabAt, resetAt;
        private final Seq<UnlockableContent> list = new Seq<>();
        private final float[] knobs = new float[8];
        View(Dialog dialog){
            this.dialog = dialog;
            reload();
        }
        private void reload(){
            draft = (Vars.net.client() || Vars.state.isGame() ? Config.active : Config.stored()).copy();
            seen = Config.version;
            refilter();
        }
        private boolean editable(){
            return !Vars.net.client() || Net.canEdit;
        }
        private void apply(){
            if(!editable()) return;
            draft.sanitize();
            Net.saveConfig(draft.copy());
            seen = Config.version;
        }
        @Override
        protected void appeared(){
            tabAt = Time.millis();
            if(Vars.net.client()) Net.requestConfig();
            reload();
        }
        @Override
        public void act(float delta){
            super.act(delta);
            if(seen != Config.version) reload();
        }
        private double get(String key){
            return switch(key){
                case "item_limit" -> draft.itemLimit;
                case "unit_limit" -> draft.unitLimit;
                case "spin_ticks" -> draft.spinTicks;
                case "attempt_limit" -> draft.attemptLimit;
                case "attempt_window" -> draft.attemptWindowSeconds;
                case "house_edge" -> draft.houseEdge;
                case "min_chance" -> draft.minChance;
                case "max_chance" -> draft.maxChance;
                case "global_multiplier" -> draft.globalMultiplier;
                case "unit_multiplier" -> draft.unitMultiplier;
                case "tier_gap" -> draft.tierGap;
                default -> draft.craftMultiplier;
            };
        }
        private void set(String key, double value){
            switch(key){
                case "item_limit" -> draft.itemLimit = (int)Math.round(value);
                case "unit_limit" -> draft.unitLimit = (int)Math.round(value);
                case "spin_ticks" -> draft.spinTicks = (int)Math.round(value);
                case "attempt_limit" -> draft.attemptLimit = (int)Math.round(value);
                case "attempt_window" -> draft.attemptWindowSeconds = (int)Math.round(value);
                case "house_edge" -> draft.houseEdge = value;
                case "min_chance" -> draft.minChance = value;
                case "max_chance" -> draft.maxChance = value;
                case "global_multiplier" -> draft.globalMultiplier = value;
                case "unit_multiplier" -> draft.unitMultiplier = value;
                case "tier_gap" -> draft.tierGap = value;
                default -> draft.craftMultiplier = value;
            }
            draft.sanitize();
        }
        private static double[] range(String key){
            return switch(key){
                case "item_limit" -> new double[]{1, 100, 1};
                case "unit_limit" -> new double[]{1, 8, 1};
                case "spin_ticks" -> new double[]{20, 200, 5};
                case "attempt_limit" -> new double[]{0, 60, 1};
                case "attempt_window" -> new double[]{0, 600, 10};
                case "house_edge" -> new double[]{0.5, 1, 0.01};
                case "min_chance" -> new double[]{0, 0.2, 0.005};
                case "max_chance" -> new double[]{0.1, 1, 0.05};
                case "global_multiplier" -> new double[]{0.1, 5, 0.1};
                case "unit_multiplier" -> new double[]{0.5, 5, 0.1};
                case "tier_gap" -> new double[]{1, 50, 0.5};
                default -> new double[]{1, 3, 0.05};
            };
        }
        private String[] keys(){
            return tab == 0 ? GAME : BALANCE;
        }
        private void refilter(){
            list.clear();
            for(Item item : Vars.content.items()){
                if(filter != 1 && !item.hidden) list.add(item);
            }
            for(UnitType unit : Vars.content.units()){
                if(filter != 0 && !Values.builtInBlacklisted(unit)) list.add(unit);
            }
            if(filter == 2) list.retainAll(c -> changed(Values.id(c)));
            scroll = Mathf.clamp(scroll, 0, Math.max(0, list.size - ROWS));
        }
        private boolean changed(String id){
            return draft.overrides.containsKey(id) || draft.multipliers.containsKey(id) || draft.blacklist.contains(id);
        }
        private void slide(float mx){
            String key = keys()[sliding];
            double[] range = range(key);
            double raw = range[0] + Mathf.clamp((mx - 148) / 96f) * (range[1] - range[0]);
            set(key, Math.round(raw / range[2]) * range[2]);
        }
        private int sliderAt(float mx, float my){
            if(tab == 2 || !editable()) return -1;
            for(int i = 0; i < keys().length; i++){
                if(inBox(mx, my, 144, 45 + i * 24, 104, 18)) return i;
            }
            return -1;
        }
        @Override
        protected void pressed(float mx, float my){
            sliding = sliderAt(mx, my);
        }
        @Override
        protected void dragging(float mx, float my){
            if(sliding >= 0) slide(mx);
        }
        @Override
        protected void released(float mx, float my){
            if(sliding >= 0) apply();
            sliding = -1;
        }
        @Override
        protected void swiped(int direction){
            if(sliding < 0) wheel(direction);
        }
        @Override
        protected void wheel(int direction){
            if(tab == 2) scroll = Mathf.clamp(scroll + direction, 0, Math.max(0, list.size - ROWS));
        }
        @Override
        protected boolean key(KeyCode key){
            if(key == KeyCode.escape || key == KeyCode.back) dialog.hide();
            return true;
        }
        @Override
        protected void click(float mx, float my, boolean alternate){
            if(inBox(mx, my, WIDTH - 20, 2, 18, 18)){
                dialog.hide();
                return;
            }
            for(int i = 0; i < TABS.length; i++){
                if(inBox(mx, my, 8 + i * 91, 22, 90, 16)){
                    tab = i;
                    scroll = 0;
                    tabAt = Time.millis();
                    sliding = -1;
                    UpgraderDialog.clickSound();
                    return;
                }
            }
            if(tab == 2 && inBox(mx, my, 8, 214, 132, 18)){
                filter = (filter + 1) % 3;
                scroll = 0;
                refilter();
                return;
            }
            if(!editable()) return;
            if(inBox(mx, my, 148, 214, 132, 18)){
                if(Time.millis() - resetAt < 3000){
                    draft = new Config();
                    resetAt = 0;
                    apply();
                    refilter();
                }else{
                    resetAt = Time.millis();
                }
                UpgraderDialog.clickSound();
                return;
            }
            if(tab == 2) clickPrice(mx, my);
            else clickValue(mx, my);
        }
        private void clickValue(float mx, float my){
            sliding = sliderAt(mx, my);
            if(sliding >= 0){
                slide(mx);
                sliding = -1;
                apply();
                return;
            }
            for(int i = 0; i < keys().length; i++){
                String key = keys()[i];
                int ry = 45 + i * 24;
                double step = range(key)[2];
                if(inBox(mx, my, 130, ry, 14, 18) || inBox(mx, my, 248, ry, 14, 18)){
                    set(key, Math.round((get(key) + (mx < 200 ? -step : step)) * 1000.0) / 1000.0);
                    apply();
                    UpgraderDialog.clickSound();
                }else if(inBox(mx, my, 8, ry, 120, 18) || inBox(mx, my, 262, ry, 20, 18)){
                    Vars.ui.showTextInput(tr(key), tr(key + ".tooltip"), 16, exact(get(key)), false, text -> {
                        double value = Strings.parseDouble(text, -1);
                        if(value >= 0){
                            set(key, value);
                            apply();
                        }
                    });
                }
            }
        }
        private void clickPrice(float mx, float my){
            for(int i = 0; i < ROWS && scroll + i < list.size; i++){
                int ry = 42 + i * 24;
                if(!inBox(mx, my, 8, ry, 272, 22)) continue;
                UnlockableContent content = list.get(scroll + i);
                String id = Values.id(content);
                if(mx >= 258){
                    if(!draft.blacklist.remove(id)) draft.blacklist.add(id);
                }else if(inBox(mx, my, 164, ry, 18, 22) || inBox(mx, my, 236, ry, 18, 22)){
                    double next = Math.round(draft.multipliers.get(id, 1.0) * (mx < 200 ? 0.8 : 1.25) * 100.0) / 100.0;
                    if(Math.abs(next - 1) < 0.03) draft.multipliers.remove(id);
                    else draft.multipliers.put(id, Math.max(0.05, Math.min(100, next)));
                }else if(inBox(mx, my, 182, ry, 54, 22)){
                    Vars.ui.showTextInput(content.localizedName, tr("base_price"), 16, draft.overrides.containsKey(id) ? exact(draft.overrides.get(id)) : "", false, text -> {
                        double value = Strings.parseDouble(text, -1);
                        if(value > 0) draft.overrides.put(id, value);
                        else draft.overrides.remove(id);
                        apply();
                        refilter();
                    });
                    return;
                }else{
                    return;
                }
                apply();
                UpgraderDialog.clickSound();
                return;
            }
        }
        @Override
        protected void paint(){
            long now = Time.millis();
            panel();
            String title = tr("title");
            float size = Math.min(1.4f, 230f / Math.max(1f, textWidth(title)));
            text(title, (float)Math.floor(144 - textWidth(title) * size / 2f), 6, size, Style.TEXT, true);
            text("×", WIDTH - 13, 6, hover(WIDTH - 20, 2, 18, 18) ? 0xffffffff : Style.DIM, true);
            for(int i = 0; i < TABS.length; i++) button(8 + i * 91, 22, 90, 16, tr("tab." + TABS[i]), Style.TEXT, tab == i, true);
            if(tab == 2) drawPrices(now);
            else drawValues(now);
            if(tab == 2) button(8, 214, 132, 18, tr("filter." + filter), Style.TEXT, false, true);
            else if(!editable()) fitted(tr("readonly"), 10, 219, 132, 0xffff5555, false);
            else fitted(tr("autosave"), 10, 219, 132, Style.DIM, false);
            boolean confirm = now - resetAt < 3000;
            button(148, 214, 132, 18, tr(confirm ? "reset_confirm" : "reset"), confirm ? 0xffff5555 : Style.TEXT, false, editable());
        }
        private float slideIn(long now, int row){
            float t = Mathf.clamp((now - tabAt - row * 35f) / 220f);
            return (1f - backOut(t)) * 40f;
        }
        private void drawValues(long now){
            String hint = null;
            for(int i = 0; i < keys().length; i++){
                String key = keys()[i];
                double[] range = range(key);
                float ry = 45 + i * 24, shift = Math.round(slideIn(now, i));
                Style.card(this, (int)(8 + shift), (int)ry - 1, (int)(280 + shift), (int)ry + 21, 4, Style.CARD_BORDER, Style.CARD_TOP, Style.CARD_BOTTOM);
                fitted(tr(key), 14 + shift, ry + 2, 112, Style.TEXT, true);
                text(exact(get(key)), 14 + shift, ry + 12, Style.GOLD, false);
                button(130 + shift, ry + 2, 14, 16, "-", Style.TEXT, false, editable());
                button(248 + shift, ry + 2, 14, 16, "+", Style.TEXT, false, editable());
                text("?", 270 + shift, ry + 6, hover(264, ry, 16, 18) ? Style.GOLD : Style.DIM, true);
                float target = (float)Mathf.clamp((float)((get(key) - range[0]) / (range[1] - range[0])));
                knobs[i] = Mathf.lerp(knobs[i], target, 0.25f);
                int filled = (int)(148 + knobs[i] * 96 + shift);
                Style.rounded(this, (int)(148 + shift), (int)ry + 8, (int)(244 + shift), (int)ry + 13, 2, Style.TRACK, Style.TRACK);
                Style.rounded(this, (int)(148 + shift), (int)ry + 8, Math.max((int)(150 + shift), filled), (int)ry + 13, 2, Style.ZONE_FROM, Style.ZONE_TO);
                int grow = sliding == i || hover(144, ry, 104, 18) ? 1 : 0;
                Style.rounded(this, filled - 2 - grow, (int)ry + 5 - grow, filled + 3 + grow, (int)ry + 16 + grow, 2, Style.GOLD, Style.GOLD);
                if(hover(8, ry, 120, 18) || hover(262, ry, 20, 18)) hint = tr(key + ".tooltip");
            }
            if(hint != null) hintBox(hint);
        }
        private void hintBox(String hint){
            float ty = Mathf.clamp(mouseY + 12, 42, 176);
            Style.card(this, 30, (int)ty, 258, (int)ty + 34, 4, Style.GOLD, Style.FACE, Style.FACE);
            block(hint, "", 144, ty + 4, 216, 28);
        }
        private void drawPrices(long now){
            if(list.isEmpty()) centered(tr("empty"), 144, 110, 250, Style.DIM);
            for(int i = 0; i < ROWS && scroll + i < list.size; i++){
                UnlockableContent content = list.get(scroll + i);
                String id = Values.id(content);
                int ry = 42 + i * 24, shift = Math.round(slideIn(now, i));
                boolean off = draft.blacklist.contains(id);
                Style.card(this, 8 + shift, ry, 280 + shift, ry + 22, 4, changed(id) ? Style.GOLD : Style.CARD_BORDER, Style.CARD_TOP, Style.CARD_BOTTOM);
                icon(content.uiIcon, 12 + shift, ry + 3, 16, off ? 0.35f : 1f);
                fitted(content.localizedName, 32 + shift, ry + 3, 128, off ? Style.DIM : Style.TEXT, true);
                double base = draft.overrides.get(id, Values.raw(content));
                double total = base * draft.globalMultiplier * draft.multipliers.get(id, 1.0) * (content instanceof UnitType ? draft.unitMultiplier : 1);
                fitted("×" + exact(draft.multipliers.get(id, 1.0)), 32 + shift, ry + 13, 128, Style.DIM, false);
                button(164 + shift, ry + 3, 16, 16, "-", Style.TEXT, false, editable());
                button(182 + shift, ry + 3, 52, 16, compact(Math.round(total)), Style.GOLD, draft.overrides.containsKey(id), editable());
                button(236 + shift, ry + 3, 16, 16, "+", Style.TEXT, false, editable());
                button(258 + shift, ry + 3, 18, 16, off ? "×" : "+", off ? 0xffff5555 : 0xff55ff55, false, editable());
                if(!off){
                    rect(262 + shift, ry + 5, 11, 11, 0xff262c3a);
                    for(int p = 0; p < 3; p++) rect(263 + shift + p, ry + 9 + p, 2, 2, 0xff55ff55);
                    for(int p = 0; p < 5; p++) rect(266 + shift + p, ry + 11 - p, 2, 2, 0xff55ff55);
                }
            }
            if(list.size > ROWS){
                float h = 166f * ROWS / list.size;
                rect(283, 42, 2, 166, Style.TRACK);
                rect(283, 42 + (166 - h) * scroll / (list.size - ROWS), 2, h, Style.GOLD);
            }
        }
    }
}
        }
        }
        private void clickPrice(float mx, float my){
            for(int i = 0; i < ROWS && scroll + i < list.size; i++){
                int ry = 42 + i * 24;
                if(!inBox(mx, my, 8, ry, 272, 22)) continue;
                UnlockableContent content = list.get(scroll + i);
                String id = Values.id(content);
                if(mx >= 258){
                    if(!draft.blacklist.remove(id)) draft.blacklist.add(id);
                }else if(inBox(mx, my, 164, ry, 18, 22) || inBox(mx, my, 236, ry, 18, 22)){
                    double next = Math.round(draft.multipliers.get(id, 1.0) * (mx < 200 ? 0.8 : 1.25) * 100.0) / 100.0;
                    if(Math.abs(next - 1) < 0.03) draft.multipliers.remove(id);
                    else draft.multipliers.put(id, Math.max(0.05, Math.min(100, next)));
                }else if(inBox(mx, my, 182, ry, 54, 22)){
                    Vars.ui.showTextInput(content.localizedName, tr("base_price"), 16, draft.overrides.containsKey(id) ? exact(draft.overrides.get(id)) : "", false, text -> {
                        double value = Strings.parseDouble(text, -1);
                        if(value > 0) draft.overrides.put(id, value);
                        else draft.overrides.remove(id);
                        apply();
                        refilter();
                    });
                    return;
                }else{
                    return;
                }
                apply();
                UpgraderDialog.clickSound();
                return;
            }
        }
        @Override
        protected void paint(){
            long now = Time.millis();
            panel();
            String title = tr("title");
            float size = Math.min(1.4f, 230f / Math.max(1f, textWidth(title)));
            text(title, (float)Math.floor(144 - textWidth(title) * size / 2f), 6, size, Style.TEXT, true);
            text("×", WIDTH - 13, 6, hover(WIDTH - 20, 2, 18, 18) ? 0xffffffff : Style.DIM, true);
            for(int i = 0; i < TABS.length; i++) button(8 + i * 91, 22, 90, 16, tr("tab." + TABS[i]), Style.TEXT, tab == i, true);
            if(tab == 2) drawPrices(now);
            else drawValues(now);
            if(tab == 2) button(8, 214, 132, 18, tr("filter." + filter), Style.TEXT, false, true);
            else if(!editable()) fitted(tr("readonly"), 10, 219, 132, 0xffff5555, false);
            else fitted(tr("autosave"), 10, 219, 132, Style.DIM, false);
            boolean confirm = now - resetAt < 3000;
            button(148, 214, 132, 18, tr(confirm ? "reset_confirm" : "reset"), confirm ? 0xffff5555 : Style.TEXT, false, editable());
        }
        private float slideIn(long now, int row){
            float t = Mathf.clamp((now - tabAt - row * 35f) / 220f);
            return (1f - backOut(t)) * 40f;
        }
        private void drawValues(long now){
            String hint = null;
            for(int i = 0; i < keys().length; i++){
                String key = keys()[i];
                double[] range = range(key);
                float ry = 46 + i * 28, shift = Math.round(slideIn(now, i));
                Style.card(this, (int)(8 + shift), (int)ry - 2, (int)(280 + shift), (int)ry + 22, 4, Style.CARD_BORDER, Style.CARD_TOP, Style.CARD_BOTTOM);
                fitted(tr(key), 14 + shift, ry + 2, 112, Style.TEXT, true);
                text(exact(get(key)), 14 + shift, ry + 12, Style.GOLD, false);
                button(130 + shift, ry + 2, 14, 16, "-", Style.TEXT, false, editable());
                button(248 + shift, ry + 2, 14, 16, "+", Style.TEXT, false, editable());
                text("?", 270 + shift, ry + 6, hover(264, ry, 16, 18) ? Style.GOLD : Style.DIM, true);
                float target = (float)Mathf.clamp((float)((get(key) - range[0]) / (range[1] - range[0])));
                knobs[i] = Mathf.lerp(knobs[i], target, 0.25f);
                int filled = (int)(148 + knobs[i] * 96 + shift);
                Style.rounded(this, (int)(148 + shift), (int)ry + 8, (int)(244 + shift), (int)ry + 13, 2, Style.TRACK, Style.TRACK);
                Style.rounded(this, (int)(148 + shift), (int)ry + 8, Math.max((int)(150 + shift), filled), (int)ry + 13, 2, Style.ZONE_FROM, Style.ZONE_TO);
                int grow = sliding == i || hover(144, ry, 104, 18) ? 1 : 0;
                Style.rounded(this, filled - 2 - grow, (int)ry + 5 - grow, filled + 3 + grow, (int)ry + 16 + grow, 2, Style.GOLD, Style.GOLD);
                if(hover(8, ry, 120, 18) || hover(262, ry, 20, 18)) hint = tr(key + ".tooltip");
            }
            if(hint != null) hintBox(hint);
        }
        private void hintBox(String hint){
            float ty = Mathf.clamp(mouseY + 12, 42, 176);
            Style.card(this, 30, (int)ty, 258, (int)ty + 34, 4, Style.GOLD, Style.FACE, Style.FACE);
            block(hint, "", 144, ty + 4, 216, 28);
        }
        private void drawPrices(long now){
            if(list.isEmpty()) centered(tr("empty"), 144, 110, 250, Style.DIM);
            for(int i = 0; i < ROWS && scroll + i < list.size; i++){
                UnlockableContent content = list.get(scroll + i);
                String id = Values.id(content);
                int ry = 42 + i * 24, shift = Math.round(slideIn(now, i));
                boolean off = draft.blacklist.contains(id);
                Style.card(this, 8 + shift, ry, 280 + shift, ry + 22, 4, changed(id) ? Style.GOLD : Style.CARD_BORDER, Style.CARD_TOP, Style.CARD_BOTTOM);
                icon(content.uiIcon, 12 + shift, ry + 3, 16, off ? 0.35f : 1f);
                fitted(content.localizedName, 32 + shift, ry + 3, 128, off ? Style.DIM : Style.TEXT, true);
                double base = draft.overrides.get(id, Values.raw(content));
                double total = base * draft.globalMultiplier * draft.multipliers.get(id, 1.0) * (content instanceof UnitType ? draft.unitMultiplier : 1);
                fitted("×" + exact(draft.multipliers.get(id, 1.0)), 32 + shift, ry + 13, 128, Style.DIM, false);
                button(164 + shift, ry + 3, 16, 16, "-", Style.TEXT, false, editable());
                button(182 + shift, ry + 3, 52, 16, compact(Math.round(total)), Style.GOLD, draft.overrides.containsKey(id), editable());
                button(236 + shift, ry + 3, 16, 16, "+", Style.TEXT, false, editable());
                button(258 + shift, ry + 3, 18, 16, off ? "×" : "+", off ? 0xffff5555 : 0xff55ff55, false, editable());
                if(!off){
                    rect(262 + shift, ry + 5, 11, 11, 0xff262c3a);
                    for(int p = 0; p < 3; p++) rect(263 + shift + p, ry + 9 + p, 2, 2, 0xff55ff55);
                    for(int p = 0; p < 5; p++) rect(266 + shift + p, ry + 11 - p, 2, 2, 0xff55ff55);
                }
            }
            if(list.size > ROWS){
                float h = 166f * ROWS / list.size;
                rect(283, 42, 2, 166, Style.TRACK);
                rect(283, 42 + (166 - h) * scroll / (list.size - ROWS), 2, h, Style.GOLD);
            }
        }
    }
}
