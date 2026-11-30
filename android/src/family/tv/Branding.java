package family.tv;
import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import org.json.JSONObject;
import java.io.*;
/** Local-only branding. No network permission, uploads or external-storage paths. */
final class Branding {
 static final int PICK=901;
 static JSONObject config(Context c){try(InputStream in=c.getAssets().open("profile.json")){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[1024];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return new JSONObject(out.toString("UTF-8"));}catch(Exception e){return new JSONObject();}}
 static String title(Context c){return config(c).optString("title","我的电视空间");}
 static String app(Context c,String key){return c.getSharedPreferences("branding",0).getString(key,config(c).optString(key,""));}
 static void pick(Activity a){a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),PICK);}
 static void save(Context c,Uri uri)throws IOException{
  byte[] data;try(InputStream in=c.getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
   if(in==null)throw new IOException("无法读取图片");byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>10*1024*1024)throw new IOException("图片请小于10MB");out.write(b,0,n);}data=out.toByteArray();
  }
  BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,bounds);
  if(bounds.outWidth<=0||bounds.outHeight<=0||(long)bounds.outWidth*bounds.outHeight>40000000)throw new IOException("图片尺寸过大或格式不支持");
  BitmapFactory.Options opt=new BitmapFactory.Options();opt.inSampleSize=1;while(Math.max(bounds.outWidth,bounds.outHeight)/opt.inSampleSize>2048){opt.inSampleSize=opt.inSampleSize==0?2:opt.inSampleSize*2;}
  Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length,opt);if(b==null)throw new IOException("图片解码失败");
  File tmp=new File(c.getFilesDir(),"brand-new.png"),dest=new File(c.getFilesDir(),"brand.png");try(FileOutputStream out=new FileOutputStream(tmp)){if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("图片保存失败");}finally{b.recycle();}
  if(!tmp.renameTo(dest))throw new IOException("替换图片失败");
 }
 static Bitmap image(Context c){Bitmap b=BitmapFactory.decodeFile(new File(c.getFilesDir(),"brand.png").getPath());if(b!=null)return b;try(InputStream in=c.getAssets().open("cover.dat")){return BitmapFactory.decodeStream(in);}catch(Exception e){return null;}}
}
