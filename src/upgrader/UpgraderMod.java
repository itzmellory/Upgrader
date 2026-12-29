package upgrader;
import arc.Core;
import arc.Events;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.gen.Icon;
import mindustry.mod.Mod;
import upgrader.ui.ConfigDialog;
import upgrader.ui.HudButton;
import upgrader.ui.UpgraderDialog;
public class UpgraderMod extends Mod{
    public UpgraderMod(){
        Net.init();
        if(!Vars.headless){
            Events.on(ClientLoadEvent.class, e -> setupUi());
        }
    }
    private void setupUi(){
        UpgraderDialog.init();
        HudButton.create();
        Vars.ui.settings.addCategory(Core.bundle.get("upgrader.config.title"), Icon.refresh, table -> table.button(Core.bundle.get("upgrader.config.title"), Icon.settings, ConfigDialog::open).size(320f, 60f));
        Vars.ui.menufrag.addButton(Core.bundle.get("upgrader.name"), Icon.refresh, ConfigDialog::open);
        Vars.ui.paused.shown(() -> Core.app.post(() -> {
            if(Vars.ui.paused.cont.find("upgrader-config") == null){
                Vars.ui.paused.cont.row();
                Vars.ui.paused.cont.button(Core.bundle.get("upgrader.config.title"), Icon.refresh, ConfigDialog::open).name("upgrader-config").colspan(2).height(55f).fillX();
            }
        }));
    }
}
