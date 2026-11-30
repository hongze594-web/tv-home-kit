package family.tv;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.io.File;
import java.io.FileNotFoundException;

/** A local import endpoint restricted to the Android shell and privileged system callers. */
public class CompanyPlanProvider extends ContentProvider {
    public boolean onCreate() { return true; }
    private Context allowed() {
        Context c = getContext();
        c.enforceCallingOrSelfPermission("android.permission.DUMP", "Authorized local setup required");
        return c;
    }
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        Context c = allowed();
        if (!"/incoming".equals(uri.getPath()) || !"w".equals(mode)) throw new FileNotFoundException("Unknown endpoint");
        return ParcelFileDescriptor.open(new File(CompanyPlan.directory(c), "incoming"),
                ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE | ParcelFileDescriptor.MODE_WRITE_ONLY);
    }
    public Bundle call(String method, String arg, Bundle extras) {
        Context c = allowed();
        try {
            if (!"status".equals(method)) {
                if (arg == null || !arg.matches("[a-f0-9]{64}")) throw new IllegalArgumentException("Invalid digest");
                if ("activate".equals(method)) {
                    if (extras == null) throw new IllegalArgumentException("Missing prior plan");
                    CompanyPlan.activate(c, arg, extras.getString("previous"));
                }
                else if ("restore".equals(method)) CompanyPlan.restore(c, arg);
                else throw new IllegalArgumentException("Unknown operation");
            }
            Bundle result = new Bundle();
            String active = CompanyPlan.prefs(c).getString("active", "");
            result.putString("active", active.isEmpty() ? "none" : active);
            return result;
        } catch (Exception e) { throw new IllegalArgumentException(e.getMessage(), e); }
    }
    public Cursor query(Uri u, String[] p, String s, String[] a, String o) { throw new UnsupportedOperationException(); }
    public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
    public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
    public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    public String getType(Uri u) { return null; }
}
