package family.tv;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Pure logic: countdown cannot be extended by backgrounding or a backwards clock. */
public final class Policy {
    private Policy() {}
    public static boolean allowedPackage(String pkg,String own,boolean adult,boolean childOpen,boolean timeLeft,boolean castVerified){
        if(pkg==null||pkg.isEmpty())return false;
        if(pkg.equals(own)||adult)return true;
        return childOpen&&timeLeft&&pkg.equals("com.cibn.tv");
    }
    public static long remaining(long startWall, long endWall, long endElapsed,
                                 long nowWall, long nowElapsed, boolean sameBoot) {
        if (nowWall < startWall) return 0;
        long wall = Math.max(0, endWall - nowWall);
        return sameBoot ? Math.max(0, Math.min(wall, endElapsed - nowElapsed)) : wall;
    }
    public static long quota(long limit, long used) { return Math.max(0, limit - Math.max(0, used)); }
    public static long charge(long budget, long remaining) { return Math.max(0, Math.min(budget, budget - remaining)); }
    public static boolean validPattern(String pattern) {
        return pattern != null && pattern.matches("[UDLR]{6}") && pattern.chars().distinct().count() > 1;
    }
    public static String hash(String salt, String value) {
        try {
            byte[] digest=MessageDigest.getInstance("SHA-256").digest((salt+":"+value).getBytes(StandardCharsets.UTF_8));
            StringBuilder out=new StringBuilder();
            for(byte b:digest) out.append(String.format("%02x",b & 255));
            return out.toString();
        } catch(Exception e) { throw new IllegalStateException(e); }
    }
    public static boolean matches(String salt, String pattern, String expected) {
        return MessageDigest.isEqual(hash(salt,pattern).getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
    }
}
