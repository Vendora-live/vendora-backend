package com.vendora.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A phone with the app on which this user is signed in. */
@Entity
@Table(name = "push_devices")
@Getter
@Setter
public class PushDevice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    /** Firebase installation id. Whoever knows it and our key can write to the phone: never log it. */
    @Column(nullable = false, unique = true, length = 200)
    private String installationId;

    @Column(nullable = false, length = 2)
    private String language;
}
