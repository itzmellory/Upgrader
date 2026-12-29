package upgrader.ui;
import arc.Core;
import arc.func.Cons;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.Strings;
import mindustry.graphics.Pal;
import mindustry.ui.dialogs.BaseDialog;
import upgrader.Config;
import upgrader.Net;
import arc.graphics.Color;
public class ConfigDialog extends BaseDialog{
    private final Config draft;
    private final boolean editable;
    public static void open(){
        new ConfigDialog().show();
    }
    private ConfigDialog(){
        super(Core.bundle.get("upgrader.config.title"));
        boolean client = mindustry.Vars.net.client();
        editable = !client || Net.canEdit;
        draft = (client || mindustry.Vars.state.isGame() ? Config.active : Config.stored()).copy();
        String scope = !client ? "local" : editable ? "server_edit" : "server_view";
        cont.add(Core.bundle.get("upgrader.config.scope." + scope)).color(Color.lightGray).wrap().width(Math.min(500f, Core.graphics.getWidth() / arc.scene.ui.layout.Scl.scl() - 40f)).row();
        cont.pane(table -> {
            row(table, "house_edge", draft.houseEdge, v -> draft.houseEdge = v);
            row(table, "min_chance", draft.minChance, v -> draft.minChance = v);
            row(table, "max_chance", draft.maxChance, v -> draft.maxChance = v);
            row(table, "spin_ticks", draft.spinTicks, v -> draft.spinTicks = v.intValue());
            row(table, "stack_size", draft.stackSize, v -> draft.stackSize = v.intValue());
            row(table, "max_target_count", draft.maxTargetCount, v -> draft.maxTargetCount = v.intValue());
            row(table, "attempt_limit", draft.attemptLimit, v -> draft.attemptLimit = v.intValue());
            row(table, "attempt_window", draft.attemptWindowSeconds, v -> draft.attemptWindowSeconds = v.intValue());
            row(table, "global_multiplier", draft.globalMultiplier, v -> draft.globalMultiplier = v);
        }).growY().row();
        cont.button(Core.bundle.get("upgrader.config.item_prices"), () -> new PricesDialog(draft, editable).show()).size(280f, 55f).padTop(8f);
        addCloseButton();
        if(editable){
            buttons.button("@ok", () -> {
                Net.saveConfig(draft);
                hide();
            }).size(210f, 64f);
        }
    }
    static String exact(double value){
        return value == Math.rint(value) && Math.abs(value) < 1.0E15 ? Long.toString((long)value) : Double.toString(value);
    }
    private void row(Table table, String key, double value, Cons<Double> set){
        table.add(Core.bundle.get("upgrader.config." + key)).left().padRight(12f).tooltip(Core.bundle.get("upgrader.config." + key + ".tooltip"));
        TextField field = table.field(exact(value), text -> {
            double parsed = Strings.parseDouble(text, -1);
            if(parsed >= 0) set.get(parsed);
        }).width(160f).valid(text -> Strings.parseDouble(text, -1) >= 0).get();
        field.setDisabled(!editable);
        table.row();
        table.add(Core.bundle.get("upgrader.config." + key + ".tooltip")).color(Pal.gray.cpy().mul(1.8f)).fontScale(0.8f).wrap().width(320f).colspan(2).left().padBottom(8f).row();
    }
}
