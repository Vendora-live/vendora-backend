package com.vendora.notification.internal;

/** One entry of the bell for one phone, so a retry after a failure never rings the user's other phones again. */
record PushNeeded(Long notificationId, Long deviceId) {}
