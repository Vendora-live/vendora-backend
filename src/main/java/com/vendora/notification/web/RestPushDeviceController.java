package com.vendora.notification.web;

import com.vendora.notification.IPushDeviceService;
import com.vendora.notification.dto.DtoPushDevice;
import com.vendora.shared.utils.RootEntity;
import com.vendora.shared.web.RestBaseController;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The mobile app reports its phone after signing in and takes it back before signing out. */
@RestController
@RequestMapping("/api/devices")
@RequiredArgsConstructor
public class RestPushDeviceController extends RestBaseController {

    private final IPushDeviceService devices;

    @PutMapping
    public RootEntity<Void> register(@AuthenticationPrincipal UserDetails userDetails, @Valid @RequestBody DtoPushDevice device) {
        devices.register(getUserIdByToken(userDetails), device);
        return ok();
    }

    @DeleteMapping("/{installationId}")
    public RootEntity<Void> unregister(@AuthenticationPrincipal UserDetails userDetails, @PathVariable String installationId) {
        devices.unregister(getUserIdByToken(userDetails), installationId);
        return ok();
    }
}
