package family.tv;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
/** Neutral original vector art; user images remain in private local app storage. */
final class ScreenArt extends View {
 private final Paint p=new Paint(3);private final FamilyTheme.Paper bg=new FamilyTheme.Paper();
 private final boolean motion,portrait;private final Bitmap logo;private final long began=SystemClock.uptimeMillis();
 static View create(Context c){return new ScreenArt(c,false,false);}static View animated(Context c){return new ScreenArt(c,true,false);}static View looping(Context c){return new ScreenArt(c,true,false);}static View portrait(Context c){return new ScreenArt(c,false,true);}
 private ScreenArt(Context c,boolean m,boolean portrait){super(c);motion=m;this.portrait=portrait;logo=Branding.image(c);}
 private void label(Canvas c,String t,float x,float y,float size){p.setColor(FamilyTheme.INK);p.setTextSize(size);p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));c.drawText(t,x,y,p);}
 protected void onDraw(Canvas c){super.onDraw(c);bg.drawAt(c,getWidth(),getHeight());c.save();c.scale(getWidth()/1280f,getHeight()/720f);
  RectF box=portrait?new RectF(50,50,1230,670):new RectF(840,180,1190,530);
  if(logo!=null){float s=Math.min(box.width()/logo.getWidth(),box.height()/logo.getHeight());float w=logo.getWidth()*s,h=logo.getHeight()*s;c.drawBitmap(logo,null,new RectF(box.centerX()-w/2,box.centerY()-h/2,box.centerX()+w/2,box.centerY()+h/2),p);}
  else{p.setColor(FamilyTheme.CARD);float pulse=motion?(float)Math.sin((SystemClock.uptimeMillis()-began)/2200.0)*5:0;c.drawRoundRect(box,40+pulse,40+pulse,p);label(c,"⌂",box.centerX()-35,box.centerY()+25,100);}
  if(!portrait){label(c,Branding.title(getContext()),80,100,28);label(c,"让大屏，回到你的生活。",80,320,40);label(c,"按确定继续",80,535,22);}
  c.restore();if(motion&&isShown())postInvalidateDelayed(50);
 }
}
