package upgrader.ui;
import arc.Core;
import arc.graphics.Color;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.struct.Seq;
import arc.util.Scaling;
import arc.util.Strings;
import mindustry.Vars;
import mindustry.ctype.UnlockableContent;
import mindustry.graphics.Pal;
import mindustry.type.Item;
import mindustry.type.UnitType;
import mindustry.ui.Styles;
import mindustry.ui.dialogs.BaseDialog;
import upgrader.Config;
import upgrader.Values;
import java.util.Locale;
public class PricesDialog extends BaseDialog{
    private static final String[] FILTERS = {"all", "units", "items", "changed"};
    private static final String[] SORTS = {"name", "price_up", "price_down"};
    private final Config draft;
    private final boolean editable;
    private final Table list = new Table();
    private String query = "";
    private int filter, sort;
    PricesDialog(Config draft, boolean editable){
        super(Core.bundle.get("upgrader.config.item_prices"));
        this.draft = draft;
        this.editable = editable;
        cont.table(top -> {
            top.field("", text -> {
                query = text.trim().toLowerCase(Locale.ROOT);
                rebuild();
            }).growX().get().setMessageText(Core.bundle.get("upgrader.config.search"));
            top.button(b -> b.label(() -> Core.bundle.get("upgrader.config.filter." + FILTERS[filter])), () -> {
                filter = (filter + 1) % FILTERS.length;
                rebuild();
            }).size(170f, 45f);
            top.button(b -> b.label(() -> Core.bundle.get("upgrader.config.sort." + SORTS[sort])), () -> {
                sort = (sort + 1) % SORTS.length;
                rebuild();
            }).size(170f, 45f);
        }).growX().row();
        cont.pane(list).grow();
        addCloseButton();
        rebuild();
    }
    private double total(UnlockableContent content){
        String id = Values.id(content);
        double base = draft.overrides.get(id, Values.raw(content));
        return base * draft.globalMultiplier * draft.multipliers.get(id, 1.0);
    }
    private boolean changed(String id){
        return draft.overrides.containsKey(id) || draft.multipliers.containsKey(id) || draft.blacklist.contains(id);
    }
    private void rebuild(){
        list.clear();
        list.top();
        Seq<UnlockableContent> shown = new Seq<>();
        Seq<UnlockableContent> all = new Seq<>();
        all.addAll(Vars.content.items());
        all.addAll(Vars.content.units());
        for(UnlockableContent content : all){
            if(filter == 1 && !(content instanceof UnitType)) continue;
            if(filter == 2 && !(content instanceof Item)) continue;
            if(filter == 3 && !changed(Values.id(content))) continue;
            if(!query.isEmpty() && !content.name.contains(query) && !Strings.stripColors(content.localizedName).toLowerCase(Locale.ROOT).contains(query)) continue;
            shown.add(content);
        }
        if(sort == 0) shown.sort((a, b) -> a.localizedName.compareToIgnoreCase(b.localizedName));
        else shown.sort((a, b) -> sort == 1 ? Double.compare(total(a), total(b)) : Double.compare(total(b), total(a)));
        for(UnlockableContent content : shown) row(content);
    }
    private void row(UnlockableContent content){
        String id = Values.id(content);
        boolean locked = Values.builtInBlacklisted(content);
        list.table(Styles.grayPanel, row -> {
            row.image(content.uiIcon).size(32f).scaling(Scaling.fit).pad(6f);
            row.table(names -> {
                names.add(content.localizedName).left().row();
                names.add(id).color(Color.gray).fontScale(0.8f).left();
            }).growX().left();
            row.table(edit -> {
                TextField price = edit.field(draft.overrides.containsKey(id) ? ConfigDialog.exact(draft.overrides.get(id)) : "", text -> {
                    double value = Strings.parseDouble(text, -1);
                    if(value > 0) draft.overrides.put(id, value);
                    else draft.overrides.remove(id);
                }).width(100f).get();
                price.setMessageText(ConfigDialog.exact(Math.round(Values.raw(content) * 10) / 10.0));
                price.setDisabled(!editable);
                edit.add("×").pad(4f);
                TextField multiplier = edit.field(draft.multipliers.containsKey(id) ? ConfigDialog.exact(draft.multipliers.get(id)) : "", text -> {
                    double value = Strings.parseDouble(text, -1);
                    if(value > 0 && value != 1) draft.multipliers.put(id, value);
                    else draft.multipliers.remove(id);
                }).width(70f).get();
                multiplier.setMessageText("1");
                multiplier.setDisabled(!editable);
                edit.label(() -> locked || draft.blacklist.contains(id) ? "—" : Long.toString(Math.round(total(content)))).width(80f).color(Pal.accent);
                edit.button(b -> b.label(() -> locked || draft.blacklist.contains(id) ? "[scarlet]✖" : "[green]✔"), () -> {
                    if(!draft.blacklist.remove(id)) draft.blacklist.add(id);
                }).size(45f).disabled(b -> locked || !editable);
            });
        }).width(Math.min(720f, Core.graphics.getWidth() / arc.scene.ui.layout.Scl.scl() - 20f)).padBottom(4f).row();
    }
}
