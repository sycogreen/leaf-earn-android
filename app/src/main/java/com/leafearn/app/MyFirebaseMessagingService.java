package com.leafearn.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

public class MyFirebaseMessagingService extends FirebaseMessagingService {

    private static final String TAG = "LeafEarnFCM";
    private static final String CHANNEL_ID = "leaf_earn_alerts";
    private static final String APP_HOST = "leaf-earn.hatchable.site";

    @Override
    public void onNewToken(String token) {
        super.onNewToken(token);

        // The existing app registration flow handles token upload.
        Log.d(TAG, "FCM registration token refreshed.");
    }

    @Override
    public void onMessageReceived(RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);

        Map<String, String> data = remoteMessage.getData();

        String title = data.get("title");
        String body = data.get("body");

        if (title == null || title.trim().isEmpty()) {
            title = "Leaf Earn";
        }

        if (body == null) {
            body = "";
        }

        // Read all supported deep-link fields from FCM data.
        String url = data.get("url");
        String targetRoute = data.get("target_route");
        String notificationId = data.get("notification_id");

        // Some senders may provide title/body in the notification object.
        // Data-only messages are recommended so this service handles the tap.
        if (remoteMessage.getNotification() != null) {
            if ((title == null || title.equals("Leaf Earn"))
                    && remoteMessage.getNotification().getTitle() != null) {
                title = remoteMessage.getNotification().getTitle();
            }

            if ((body == null || body.isEmpty())
                    && remoteMessage.getNotification().getBody() != null) {
                body = remoteMessage.getNotification().getBody();
            }
        }

        String destination = buildDestination(
                url,
                targetRoute,
                notificationId
        );

        showNotification(title, body, destination, targetRoute, notificationId);
    }

    private String buildDestination(
            String url,
            String targetRoute,
            String notificationId
    ) {
        String destination = null;

        // Prefer the full URL when supplied.
        if (url != null && !url.trim().isEmpty()) {
            destination = url.trim();
        }

        // Otherwise use target_route.
        if ((destination == null || destination.isEmpty())
                && targetRoute != null && !targetRoute.trim().isEmpty()) {
            destination = targetRoute.trim();
        }

        // Default only when the sender supplied no route.
        if (destination == null || destination.isEmpty()) {
            destination = "/?tab=home";
        }

        // Convert a relative route to the production app URL.
        if (destination.startsWith("/")) {
            destination = "https://" + APP_HOST + destination;
        } else if (!destination.startsWith("https://")) {
            destination = "https://" + APP_HOST + "/" + destination;
        }

        Uri parsed = Uri.parse(destination);

        // Never let notification data open an arbitrary external website.
        if (!"https".equalsIgnoreCase(parsed.getScheme())
                || !APP_HOST.equalsIgnoreCase(parsed.getHost())) {
            Log.w(TAG, "Rejected notification URL outside the Leaf Earn domain.");
            destination = "https://" + APP_HOST + "/?tab=home";
            parsed = Uri.parse(destination);
        }

        // Attach notification_id if it is not already in the URL.
        if (notificationId != null && !notificationId.trim().isEmpty()
                && parsed.getQueryParameter("notification_id") == null) {
            destination = parsed.buildUpon()
                    .appendQueryParameter("notification_id", notificationId.trim())
                    .build()
                    .toString();
        }

        return destination;
    }

    private void showNotification(
            String title,
            String body,
            String url,
            String targetRoute,
            String notificationId
    ) {
        try {
            NotificationManager manager =
                    (NotificationManager) getSystemService(
                            Context.NOTIFICATION_SERVICE
                    );

            if (manager == null) return;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel =
                        new NotificationChannel(
                                CHANNEL_ID,
                                "Leaf Earn Alerts",
                                NotificationManager.IMPORTANCE_HIGH
                        );

                channel.setDescription(
                        "Important updates from Leaf Earn"
                );

                manager.createNotificationChannel(channel);
            }

            Intent intent = new Intent(this, MainActivity.class);

            intent.setAction("com.leafearn.app.OPEN_NOTIFICATION");

            intent.putExtra("leaf_notification_url", url);
            intent.putExtra("url", url);

            if (targetRoute != null) {
                intent.putExtra("target_route", targetRoute);
            }

            if (notificationId != null) {
                intent.putExtra("notification_id", notificationId);
                intent.putExtra("leaf_notification_id", notificationId);
            }

            intent.setFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP
            );

            // A unique data URI prevents Android from reusing another
            // notification's PendingIntent and its previous extras.
            intent.setData(Uri.parse(url));

            int flags =
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                            ? PendingIntent.FLAG_UPDATE_CURRENT
                                | PendingIntent.FLAG_IMMUTABLE
                            : PendingIntent.FLAG_UPDATE_CURRENT;

            int requestCode = notificationId != null
                    ? notificationId.hashCode()
                    : (int) (System.currentTimeMillis() & 0x7fffffff);

            PendingIntent pendingIntent =
                    PendingIntent.getActivity(
                            this,
                            requestCode,
                            intent,
                            flags
                    );

            Notification.Builder builder;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder = new Notification.Builder(this, CHANNEL_ID);
            } else {
                builder = new Notification.Builder(this);
            }

            Notification notification =
                    builder
                            .setSmallIcon(R.drawable.ic_launcher)
                            .setContentTitle(
                                    title != null ? title : "Leaf Earn"
                            )
                            .setContentText(
                                    body != null ? body : ""
                            )
                            .setStyle(
                                    new Notification.BigTextStyle()
                                            .bigText(body != null ? body : "")
                            )
                            .setAutoCancel(true)
                            .setContentIntent(pendingIntent)
                            .build();

            manager.notify(requestCode, notification);

        } catch (SecurityException e) {
            Log.e(TAG, "Notification permission not granted", e);

        } catch (Exception e) {
            Log.e(TAG, "Unable to show FCM notification", e);
        }
    }
    }
