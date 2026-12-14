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

    private static final String CALL_CHANNEL = "incoming_calls";
    private static final String CHAT_CHANNEL = "chat_messages";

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

        if ("incoming_call".equals(type)) {
            String caller = message.getData().get("caller_name");
            showCallNotification(
                    caller == null || caller.isEmpty()
                            ? "Pengguna CHATTY" : caller
            );
        } else if ("chat_message".equals(type)) {
            String sender = message.getData().get("sender_name");
            String username = message.getData().get("sender_username");
            String body = message.getData().get("body");
            String messageId = message.getData().get("message_id");

            showMessageNotification(
                    sender == null || sender.isEmpty()
                            ? "Pengguna CHATTY" : sender,
                    username == null ? "" : username,
                    body == null || body.isEmpty()
                            ? "Mengirim pesan" : body,
                    messageId == null ? "" : messageId
            );
        }
    }

    private void createChannel(String id, String name, int importance) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager =
                    (NotificationManager) getSystemService(
                            Context.NOTIFICATION_SERVICE
                    );

            if (manager != null) {
                NotificationChannel channel =
                        new NotificationChannel(id, name, importance);
                channel.enableVibration(true);
                manager.createNotificationChannel(channel);
            }
        }
    }

    private PendingIntent openAppIntent(String action, int requestCode) {
        Intent intent = new Intent(this, MainActivity.class);
        if (action != null) intent.setAction(action);

        intent.addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP |
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        );

        return PendingIntent.getActivity(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT |
                (Build.VERSION.SDK_INT >= 23
                        ? PendingIntent.FLAG_IMMUTABLE : 0)
        );
    }

    private void showMessageNotification(
            String sender,
            String username,
            String body,
            String messageId
    ) {
        createChannel(
                CHAT_CHANNEL,
                "Pesan masuk",
                NotificationManager.IMPORTANCE_HIGH
        );

        int id = messageId.hashCode();
        if (id == 0) id = (int) System.currentTimeMillis();

        String title = sender;
        if (!username.isEmpty()) {
            title += " (@" + username + ")";
        }

        Notification notification =
                new NotificationCompat.Builder(this, CHAT_CHANNEL)
                        .setSmallIcon(R.drawable.chatty_logo)
                        .setContentTitle(title)
                        .setContentText(body)
                        .setStyle(
                                new NotificationCompat.BigTextStyle()
                                        .bigText(body)
                        )
                        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true)
                        .setContentIntent(openAppIntent(null, id))
                        .setDefaults(Notification.DEFAULT_ALL)
                        .build();

        NotificationManager manager =
                (NotificationManager) getSystemService(
                        Context.NOTIFICATION_SERVICE
                );

        if (manager != null) manager.notify(id, notification);
    }

    private void showCallNotification(String callerName) {
        createChannel(
                CALL_CHANNEL,
                "Panggilan masuk",
                NotificationManager.IMPORTANCE_HIGH
        );

        NotificationManager manager =
                (NotificationManager) getSystemService(
                        Context.NOTIFICATION_SERVICE
                );

        if (manager == null) return;

        PendingIntent open = openAppIntent(
                "com.chatty.messenger.INCOMING_CALL", 2026
        );

        PendingIntent accept = openAppIntent(
                "com.chatty.messenger.ACCEPT_CALL", 2027
        );

        PendingIntent reject = openAppIntent(
                "com.chatty.messenger.REJECT_CALL", 2028
        );

        Notification notification =
                new NotificationCompat.Builder(this, CALL_CHANNEL)
                        .setSmallIcon(R.drawable.chatty_logo)
                        .setContentTitle("Panggilan masuk — CHATTY")
                        .setContentText(callerName + " sedang menelepon kamu.")
                        .setCategory(NotificationCompat.CATEGORY_CALL)
                        .setPriority(NotificationCompat.PRIORITY_MAX)
                        .setAutoCancel(true)
                        .setContentIntent(open)
                        .addAction(0, "Terima", accept)
                        .addAction(0, "Tolak", reject)
                        .setVibrate(new long[]{0, 300, 150, 300, 150, 500})
                        .build();

        manager.notify(2026, notification);
    }
}
