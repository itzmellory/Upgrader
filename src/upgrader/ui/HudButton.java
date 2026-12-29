package upgrader.ui;
import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.input.KeyCode;
import arc.math.Mathf;
import arc.scene.Element;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.ui.layout.Scl;
import mindustry.Vars;
public class HudButton extends Element{
    private static final String KEY_X = "upgrader-button-x", KEY_Y = "upgrader-button-y";
    private static final float SIZE = 56f, SLOP = 8f;
    private final TextureRegion region;
    private float grabX, grabY, startX, startY;
    private boolean pressed, moved;
    private HudButton(){
        region = Core.atlas.find("upgrader-button");
        name = "upgrader-button";
        visibility = () -> Vars.state.isGame() && Vars.ui.hudfrag.shown && Vars.player.team().core() != null;
        addListener(new InputListener(){
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button){
                if(pressed) return false;
                pressed = true;
                moved = false;
                grabX = x;
                grabY = y;
                startX = event.stageX;
                startY = event.stageY;
                toFront();
                return true;
            }
            @Override
            public void touchDragged(InputEvent event, float x, float y, int pointer){
                if(!moved && Mathf.dst(startX, startY, event.stageX, event.stageY) < Scl.scl(SLOP)) return;
                moved = true;
                HudButton.this.setPosition(HudButton.this.x + x - grabX, HudButton.this.y + y - grabY);
                keepInside();
            }
            @Override
            public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button){
                pressed = false;
                if(moved) store();
                else UpgraderDialog.open();
            }
        });
    }
    public static void create(){
        HudButton button = new HudButton();
        Vars.ui.hudGroup.addChild(button);
    }
    private float rangeX(){
        return Math.max(1f, parent.getWidth() - width);
    }
    private float rangeY(){
        return Math.max(1f, parent.getHeight() - height);
    }
    private void keepInside(){
        setPosition(Mathf.clamp(x, 0f, rangeX()), Mathf.clamp(y, 0f, rangeY()));
    }
    private void store(){
        Core.settings.put(KEY_X, x / rangeX());
        Core.settings.put(KEY_Y, y / rangeY());
    }
    @Override
    public void act(float delta){
        super.act(delta);
        setSize(Scl.scl(SIZE));
        if(!pressed) setPosition(Core.settings.getFloat(KEY_X, 0.98f) * rangeX(), Core.settings.getFloat(KEY_Y, 0.55f) * rangeY());
        keepInside();
    }
    @Override
    public void draw(){
        Draw.color(1f, 1f, 1f, parentAlpha * (pressed ? 0.75f : 1f));
        Draw.rect(region, x + width / 2f, y + height / 2f, width, height);
        Draw.color();
    }
}
