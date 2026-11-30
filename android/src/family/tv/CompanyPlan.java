package family.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Immutable snapshots. Switch the active pointer only after validation and a complete write. */
final class CompanyPlan {
    static final int MAX_BYTES = 9 * 1024 * 1024;
    final String title;
    final List<String> entries = new ArrayList<>();
    final Bitmap logo;

    private CompanyPlan(byte[] bytes) throws Exception {
        JSONObject json = new JSONObject(new String(bytes, "UTF-8"));
        if (json.getInt("schema") != 1) throw new IOException("Unknown plan version");
        title = json.getString("title").trim();
        if (title.isEmpty() || title.length() > 40) throw new IOException("Invalid room name");
        JSONArray array = json.getJSONArray("entries");
        for (int i = 0; i < array.length(); i++) {
            String key = array.getString(i);
            if (!(key.equals("cast") || key.equals("hdmi") || key.equals("meeting")) || entries.contains(key))
                throw new IOException("Invalid shortcut");
            entries.add(key);
        }
        String encoded = json.getString("logo");
        if (encoded.isEmpty()) { logo = null; return; }
        byte[] png = Base64.decode(encoded, Base64.DEFAULT);
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(png, 0, png.length, bounds);
        if (!"image/png".equals(bounds.outMimeType) || bounds.outWidth < 1 || bounds.outHeight < 1
                || Math.max(bounds.outWidth, bounds.outHeight) > 1024) throw new IOException("Invalid logo");
        logo = BitmapFactory.decodeByteArray(png, 0, png.length);
        if (logo == null) throw new IOException("Cannot decode logo");
    }

    static File directory(Context c) { return c.getDir("company-plans", Context.MODE_PRIVATE); }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("company-plans", 0); }
    static byte[] read(File file) throws IOException {
        if (file.length() > MAX_BYTES) throw new IOException("Plan is too large");
        try (FileInputStream in = new FileInputStream(file); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192]; int n;
            while ((n = in.read(buffer)) != -1) {
                if (out.size() + n > MAX_BYTES) throw new IOException("Plan is too large");
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        }
    }
    static String digest(byte[] data) throws Exception {
        StringBuilder s = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(data)) s.append(String.format(Locale.ROOT, "%02x", b));
        return s.toString();
    }
    static CompanyPlan active(Context c) {
        String id = prefs(c).getString("active", "");
        if (id.isEmpty()) return null;
        try { return new CompanyPlan(read(new File(directory(c), id))); }
        catch (Exception e) { throw new IllegalStateException("无法读取会议室方案", e); }
    }
    static synchronized void activate(Context c, String id, String expected) throws Exception {
        SharedPreferences p = prefs(c);
        String old = p.getString("active", "");
        if (id.equals(old)) return;
        if (!(old.isEmpty() ? "none" : old).equals(expected))
            throw new IOException("Another setup changed the active plan; check before retrying");
        File file = new File(directory(c), id);
        byte[] bytes = read(new File(directory(c), "incoming"));
        if (!digest(bytes).equals(id)) throw new IOException("Plan checksum mismatch; retry transfer");
        new CompanyPlan(bytes);
        android.util.AtomicFile dest = new android.util.AtomicFile(file);
        java.io.FileOutputStream out = dest.startWrite();
        try { out.write(bytes); dest.finishWrite(out); }
        catch (IOException e) { dest.failWrite(out); throw e; }
        String obsolete = p.getString("previous", "");
        if (!p.edit().putString("previous", old).putString("active", id).commit()) throw new IOException("Cannot activate plan");
        if (!obsolete.isEmpty() && !obsolete.equals(id) && !obsolete.equals(old)) new File(directory(c), obsolete).delete();
    }
    static synchronized void restore(Context c, String expected) throws IOException {
        SharedPreferences p = prefs(c);
        if (!p.getString("active", "").equals(expected)) throw new IOException("Plan has since changed");
        String previous = p.getString("previous", "");
        if (!p.edit().putString("active", previous).remove("previous").commit()) throw new IOException("Cannot restore plan");
        new File(directory(c), expected).delete();
    }
}
