package upgrader.ui;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
public class Effects{
    private static class Particle{
        float x, y, vx, vy, gravity, size, spin;
        long born;
        int life, color;
        TextureRegion region;
    }
    private final Seq<Particle> particles = new Seq<>();
    private long last = Time.millis();
    public void clear(){
        particles.clear();
    }
    private Particle add(float x, float y, float vx, float vy, float gravity, float size, int life){
        Particle p = new Particle();
        p.x = x;
        p.y = y;
        p.vx = vx;
        p.vy = vy;
        p.gravity = gravity;
        p.size = size;
        p.life = life;
        p.born = Time.millis();
        particles.add(p);
        return p;
    }
    public void confetti(float x, float y, int amount){
        int[] colors = {0xffffe066, 0xfff2c94c, 0xff4cd964, 0xff55d6ff, 0xffff7ac6, 0xffffffff};
        for(int i = 0; i < amount; i++){
            float angle = Mathf.random(360f), speed = Mathf.random(40f, 170f);
            add(x, y, Mathf.cosDeg(angle) * speed, Mathf.sinDeg(angle) * speed - 60f, 190f, Mathf.random(1f, 3f), (int)Mathf.random(700f, 1500f)).color = colors[Mathf.random(colors.length - 1)];
        }
    }
    public void sparks(float x, float y, int color){
        for(int i = 0; i < 2; i++){
            add(x, y, Mathf.range(30f), Mathf.range(30f), 0f, 1f, 350).color = color;
        }
    }
    public void shatter(TextureRegion region, float x, float y){
        int w = region.width / 4, h = region.height / 4;
        if(w < 1 || h < 1) return;
        for(int i = 0; i < 4; i++){
            for(int j = 0; j < 4; j++){
                Particle p = add(x + i * 4, y + j * 4, (i - 1.5f) * 22f + Mathf.range(15f), (j - 1.5f) * 22f - 30f, 260f, 4f, 1100);
                p.region = new TextureRegion(region, i * w, j * h, w, h);
                p.spin = Mathf.range(500f);
            }
        }
    }
    public void draw(PixelView view){
        long now = Time.millis();
        float delta = Math.min(0.05f, (now - last) / 1000f);
        last = now;
        for(int i = particles.size - 1; i >= 0; i--){
            Particle p = particles.get(i);
            float age = (now - p.born) / (float)p.life;
            if(age >= 1f){
                particles.remove(i);
                continue;
            }
            p.vy += p.gravity * delta;
            p.x += p.vx * delta;
            p.y += p.vy * delta;
            float opacity = Math.min(1f, (1f - age) * 2f);
            if(p.region == null) view.rect(p.x, p.y, p.size, p.size, PixelView.fade(p.color, opacity));
            else view.image(p.region, p.x, p.y, p.size, p.size, opacity, p.spin * age);
        }
    }
}
