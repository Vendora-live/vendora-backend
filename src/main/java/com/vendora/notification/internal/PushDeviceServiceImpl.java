package com.vendora.notification.internal;

import com.vendora.notification.IPushDeviceService;
import com.vendora.notification.dto.DtoPushDevice;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
class PushDeviceServiceImpl implements IPushDeviceService {

    private final PushDeviceRepository devices;

    @Override
    public void register(Long userId, DtoPushDevice device) {
        devices.register(userId, device.installationId(), device.language());
    }

    @Override
    public void unregister(Long userId, String installationId) {
        devices.unregister(userId, installationId);
    }
}
