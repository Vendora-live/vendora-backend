package com.vendora.notification;

import com.vendora.notification.dto.DtoPushDevice;

/** Which phones get push messages. */
public interface IPushDeviceService {

    /** A phone that belonged to someone else now belongs to this user only. */
    void register(Long userId, DtoPushDevice device);

    /** Someone else's phone stays as it is. */
    void unregister(Long userId, String installationId);
}
