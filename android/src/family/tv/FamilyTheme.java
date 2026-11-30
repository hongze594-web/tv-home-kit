package family.tv;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.util.Random;

/** Muted warm beige; design values, not a medical claim about eye protection. */
final class FamilyTheme {
 static final int BACKGROUND=0xffb8ab97,EDGE=0xffaea08c,CARD=0xffc5b8a4,FOCUSED=0xffcdbda4;
 static final int INK=0xff2d2924,MUTED=0xff383026,ACCENT=0xff443020,ICON=0xffbdae96,DOT=0xff8c7b63;
 private static Bitmap grain;
 private static synchronized Bitmap grain(){
  if(grain==null){grain=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);Random random=new Random(60427);
   for(int y=0;y<96;y++)for(int x=0;x<96;x++)grain.setPixel(x,y,Color.argb(random.nextInt(5),45,41,36));
  }return grain;
 }
 static Drawable background(){return new Paper();}
 static final class Paper extends Drawable {
  private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
  private int width=-1,height=-1;
  private Shader wash;
  private final Shader texture=new BitmapShader(grain(),Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
  void drawAt(Canvas c,int w,int h){
   if(w!=width||h!=height){width=w;height=h;wash=new LinearGradient(0,0,w,h,BACKGROUND,EDGE,Shader.TileMode.CLAMP);}
   paint.setShader(wash);c.drawRect(0,0,w,h,paint);
   paint.setShader(texture);c.drawRect(0,0,w,h,paint);paint.setShader(null);
  }
  @Override public void draw(Canvas c){Rect b=getBounds();int saved=c.save();c.translate(b.left,b.top);drawAt(c,b.width(),b.height());c.restoreToCount(saved);}
  @Override public void setAlpha(int a){}
  @Override public void setColorFilter(ColorFilter f){}
  @Override public int getOpacity(){return PixelFormat.OPAQUE;}
 }
}
