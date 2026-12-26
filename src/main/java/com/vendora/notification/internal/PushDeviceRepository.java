package com.vendora.notification.internal;

import com.vendora.notification.domain.PushDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

interface PushDeviceRepository extends JpaRepository<PushDevice, Long> {

    @Query("SELECT d.id FROM PushDevice d WHERE d.userId = :userId")
    List<Long> findIdsByUserId(@Param("userId") Long userId);

    /** One statement, because the app may report the same phone twice at the same time. */
    @Transactional
    @Modifying
    @Query(value = "INSERT INTO push_devices (user_id, installation_id, language) VALUES (:userId, :installationId, :language) "
            + "ON CONFLICT (installation_id) DO UPDATE SET user_id = excluded.user_id, language = excluded.language",
            nativeQuery = true)
    void register(@Param("userId") Long userId, @Param("installationId") String installationId, @Param("language") String language);

    @Transactional
    @Modifying
    @Query("DELETE FROM PushDevice d WHERE d.installationId = :installationId AND d.userId = :userId")
    void unregister(@Param("userId") Long userId, @Param("installationId") String installationId);
}
