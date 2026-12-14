package com.chatty.messenger;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

public class ChattyMessagingService extends FirebaseMessagingService {

    private static final String CHANNEL_ID = "incoming_calls";
    private static final int NOTIFICATION_ID = 2026;

    @Override
    public void onNewToken(String token) {
        super.onNewToken(token);
        getSharedPreferences("chatty", MODE_PRIVATE)
                .edit()
                .putString("fcm_token", token)
                .apply();
    }

    @Override
    public void onMessageReceived(RemoteMessage message) {
        super.onMessageReceived(message);

        String type = message.getData().get("type");
        if (!"incoming_call".equals(type)) return;

        String callerName = message.getData().get("caller_name");
        if (callerName == null || callerName.isEmpty()) {
            callerName = "Pengguna CHATTY";
        }

        showCallNotification(callerName);
    }

    private void showCallNotification(String callerName) {
        NotificationManager manager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);

        if (manager == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Panggilan masuk",
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Notifikasi panggilan CHATTY");
            channel.enableVibration(true);
            manager.createNotificationChannel(channel);
        }

        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setAction("com.chatty.messenger.INCOMING_CALL");
        openIntent.putExtra("caller_name", callerName);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP |
                Intent.FLAG_ACTIVITY_SINGLE_TOP);

        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                2026,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT |
                        (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0)
        );

        Intent acceptIntent = new Intent(this, MainActivity.class);
        acceptIntent.setAction("com.chatty.messenger.ACCEPT_CALL");
        acceptIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP |
                Intent.FLAG_ACTIVITY_SINGLE_TOP);

        PendingIntent acceptPendingIntent = PendingIntent.getActivity(
                this, 2027, acceptIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent rejectIntent = new Intent(this, MainActivity.class);
        rejectIntent.setAction("com.chatty.messenger.REJECT_CALL");
        rejectIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP |
                Intent.FLAG_ACTIVITY_SINGLE_TOP);

        PendingIntent rejectPendingIntent = PendingIntent.getActivity(
                this, 2028, rejectIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.chatty_logo)
                .setContentTitle("Panggilan masuk — CHATTY")
                .setContentText(callerName + " sedang menelepon kamu.")
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .addAction(0, "Terima", acceptPendingIntent)
                .addAction(0, "Tolak", rejectPendingIntent)
                .setVibrate(new long[]{0, 300, 150, 300, 150, 500})
                .build();

        manager.notify(NOTIFICATION_ID, notification);
    }
}
