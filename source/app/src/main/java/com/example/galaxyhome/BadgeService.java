package com.example.galaxyhome;

import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** 앱 아이콘에 표시할 알림 개수를 센다. 개수 말고 알림 내용은 저장하거나 보내지 않는다. */
public class BadgeService extends NotificationListenerService {
    private static volatile Map<String, Integer> counts = Collections.emptyMap();
    static Runnable onChange;

    static int count(AppEntry app) {
        if (app == null) return 0;
        if (!app.isFolder()) return counts.getOrDefault(app.packageName, 0);
        int sum = 0;
        for (AppEntry member : app.members) sum += count(member);
        return sum;
    }

    @Override public void onListenerConnected() { recount(); }
    @Override public void onListenerDisconnected() { publish(Collections.emptyMap()); }
    @Override public void onNotificationPosted(StatusBarNotification n) { recount(); }
    @Override public void onNotificationRemoved(StatusBarNotification n) { recount(); }

    private void recount() {
        Map<String, Integer> next = new HashMap<>();
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all == null) return;
            for (StatusBarNotification s : all) {
                Notification n = s.getNotification();
                if (s.isOngoing() || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                next.merge(s.getPackageName(), 1, Integer::sum); // n.number는 보통 MAX_VALUE 기본값이라 건마다 1씩 더해 알림 개수를 센다
            }
        } catch (RuntimeException e) {
            Log.w("GalaxyHome", "Cannot count notifications", e);
            return;
        }
        publish(next);
    }

    private static void publish(Map<String, Integer> next) {
        counts = next;
        Runnable r = onChange;
        if (r != null) r.run();
    }
}
