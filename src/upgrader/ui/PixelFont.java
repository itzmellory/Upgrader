package upgrader.ui;
import arc.struct.IntMap;
public class PixelFont{
    private static final String DATA =
        "Aehhvhhh Buhuhhhu Cehggghe Duhhhhhu Evgugggv Fvgugggg Gehgnhhe Hhhvhhhh Is88888s J72222ic Khisihhh Lggggggv " +
        "Mhrlhhhh Nhpljhhh Oehhhhhe Puhhuggg Qehhhlid Ruhhuihh Sfge11he Tv444444 Uhhhhhhe Vhhhhha4 Whhhllrh Xha4ahhh " +
        "Yha44444 Zv1248gv Бvguhhhu Гvgggggg Д6aaaahvh Ёavguggv Жlle4ell Зeh161he Иhhjlphh Йehjlphh Л799999h Пvhhhhhh " +
        "Уhhhf1he Ф4ellle4 Цiiiiiiv1 Чhhhf111 Шllllllv Щllllllv1 Ъo88e99e Ыhhhpllp Ьggguhhu Эeh171he Юilltlli Яfhhf59h " +
        "a00e1fhf bggmphhu c00ehghe d11djhhf e00ehvgf f68u8888 g00fhhf1u hggmphhh ig0ggggg j10111hhe kggikoki lgggggg8 " +
        "m00qllhh n00uhhhh o00ehhhe p00mphugg q00djhf11 r00mpggg s00fge1u t88s8884 u00hhhhf v00hhha4 w00hhllf x00ha4ah " +
        "y00hhhf1u z00v248v б78uhhhe в00uhuhu г00vgggg д006aahvh ёa0ehvgf ж00llell з00u1e1u и00hjlph йa4hjlph к00ikoki " +
        "л007999h м00hrlhh н00hhvhh п00vhhhh т00v4444 ф04elle44 ц00iiiiv1 ч00hhf11 ш00llllv щ00llllv1 ъ00o8e9e ы00hhplp " +
        "ь00gguhu э00eh7he ю00iltli я00fhf9h 0ehjlphe 14c4444v 2eh168hv 3eh161he 4359hv11 5vgu11he 668guhhe 7vh12444 " +
        "8ehhehhe 9ehhf12c .00000gg ,00000ggg :0gg00gg !ggggg0g ?eh12404 -000v000 +044v440 =00v0v00 /122488g %hi2489h " +
        "(48ggg84 )g84448g _0000000v 'gg00000 \"kk00000 ×00ha4ah ·000g000 ≈09m09m0 —000v000 <248g842 >g84248g #aavavaa " +
        "*0k8k000 [sgggggs ]s44444s Аehhvhhh Вuhuhhhu Еvgugggv Кhisihhh Мhrlhhhh Нhhvhhhh Оehhhhhe Рuhhuggg Сehggghe " +
        "Тv444444 Хha4ahhh а00e1fhf е00ehvgf о00ehhhe р00mphugg с00ehghe у00hhhf1u х00ha4ah ";
    private static final IntMap<int[]> glyphs = new IntMap<>();
    private static final IntMap<Integer> widths = new IntMap<>();
    static{
        int at = 0;
        while(at < DATA.length()){
            char symbol = DATA.charAt(at);
            int end = DATA.indexOf(' ', at + 1);
            int[] rows = new int[end - at - 1];
            int used = 0;
            for(int i = 0; i < rows.length; i++){
                rows[i] = Character.digit(DATA.charAt(at + 1 + i), 32);
                used |= rows[i];
            }
            int width = 0;
            for(int bit = 0; bit < 5; bit++){
                if((used & (16 >> bit)) != 0) width = bit + 1;
            }
            glyphs.put(symbol, rows);
            widths.put(symbol, width);
            at = end + 1;
        }
    }
    public static boolean supports(String text){
        for(int i = 0; i < text.length(); i++){
            char symbol = text.charAt(i);
            if(symbol != ' ' && !glyphs.containsKey(symbol)) return false;
        }
        return true;
    }
    private static int advance(char symbol){
        return symbol == ' ' ? 4 : widths.get(glyphs.containsKey(symbol) ? symbol : '?') + 1;
    }
    public static int width(String text){
        int width = 0;
        for(int i = 0; i < text.length(); i++) width += advance(text.charAt(i));
        return Math.max(0, width - 1);
    }
    public static String trim(String text, int max){
        int end = text.length();
        while(end > 0 && width(text.substring(0, end)) > max) end--;
        return text.substring(0, end);
    }
    public interface Dot{
        void rect(float x, float y, float w, float h, int argb);
    }
    public static void draw(Dot dot, String text, float x, float y, float scale, int argb, boolean shadow){
        if(shadow) pass(dot, text, x + scale, y + scale, scale, (argb & 0xfcfcfc) >> 2 | argb & 0xff000000);
        pass(dot, text, x, y, scale, argb);
    }
    private static void pass(Dot dot, String text, float x, float y, float scale, int argb){
        for(int i = 0; i < text.length(); i++){
            char symbol = text.charAt(i);
            if(symbol != ' '){
                int[] rows = glyphs.get(glyphs.containsKey(symbol) ? symbol : '?');
                for(int row = 0; row < rows.length; row++){
                    int bit = 0;
                    while(bit < 5){
                        if((rows[row] & (16 >> bit)) == 0){
                            bit++;
                            continue;
                        }
                        int from = bit;
                        while(bit < 5 && (rows[row] & (16 >> bit)) != 0) bit++;
                        dot.rect(x + from * scale, y + row * scale, (bit - from) * scale, scale, argb);
                    }
                }
            }
            x += advance(symbol) * scale;
        }
    }
}
