package family.tv;
import android.service.notification.NotificationListenerService;
/** Access broker for playback state only. Never reads or stores notification content. */
public final class PlaybackAccessService extends NotificationListenerService {}
