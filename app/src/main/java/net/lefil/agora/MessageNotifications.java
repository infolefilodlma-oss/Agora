package net.lefil.agora;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.webkit.CookieManager;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.HttpsURLConnection;

public final class MessageNotifications extends Worker {
    static final String OPEN_MESSAGES = "net.lefil.agora.OPEN_MESSAGES";
    private static final String PING = "https://agora.le-fil.net/ping";
    private static final String CHANNEL = "private_messages";
    private static final int NOTICE_ID = 10;

    public MessageNotifications(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    static void schedule(Context context) {
        Constraints online = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        PeriodicWorkRequest work = new PeriodicWorkRequest.Builder(
                MessageNotifications.class, 15, TimeUnit.MINUTES)
                .setConstraints(online)
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                CHANNEL, ExistingPeriodicWorkPolicy.KEEP, work);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (!notifications.areNotificationsEnabled()
                || (Build.VERSION.SDK_INT >= 33
                    && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED)) {
            return Result.success();
        }

        String cookies = CookieManager.getInstance().getCookie(PING);
        if (cookies == null || cookies.isEmpty()) {
            updateNotification(context, notifications, 0);
            return Result.success();
        }

        try {
            updateNotification(context, notifications, fetchUnread(cookies));
            return Result.success();
        } catch (IOException | JSONException error) {
            return Result.retry();
        }
    }

    private static int fetchUnread(String cookies) throws IOException, JSONException {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(PING).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("Cookie", cookies);
        try {
            if (connection.getResponseCode() != 200) {
                throw new IOException("Friendica ping unavailable");
            }
            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream body = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int size;
                while ((size = input.read(buffer)) != -1) {
                    if (body.size() + size > 1_048_576) {
                        throw new IOException("Friendica ping response too large");
                    }
                    body.write(buffer, 0, size);
                }
                String json = new String(body.toByteArray(), StandardCharsets.UTF_8);
                return new JSONObject(json).getJSONObject("result").getInt("mail");
            }
        } finally {
            connection.disconnect();
        }
    }

    private static void updateNotification(Context context, NotificationManager manager, int unread) {
        SharedPreferences state = context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE);
        int previous = state.getInt("unread", 0);
        if (unread <= 0) {
            manager.cancel(NOTICE_ID);
        } else if (unread > previous) {
            manager.createNotificationChannel(new NotificationChannel(
                    CHANNEL, "Messages privés Agora", NotificationManager.IMPORTANCE_DEFAULT));
            Intent open = new Intent(context, AgoraActivity.class)
                    .putExtra(OPEN_MESSAGES, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            PendingIntent tap = PendingIntent.getActivity(context, 0, open,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification notification = new Notification.Builder(context, CHANNEL)
                    .setSmallIcon(android.R.drawable.stat_notify_chat)
                    .setContentTitle(unread == 1 ? "Nouveau message Agora" : "Nouveaux messages Agora")
                    .setContentText("Ouvrir les messages privés")
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setContentIntent(tap)
                    .setAutoCancel(true)
                    .build();
            manager.notify(NOTICE_ID, notification);
        }
        state.edit().putInt("unread", unread).apply();
    }
}
