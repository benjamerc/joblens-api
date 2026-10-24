package com.joblens.cv.domain.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cv")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Cv {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_id", nullable = false, unique = true, updatable = false)
    private UUID publicId;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "storage_key", nullable = false, unique = true, length = 500)
    private String storageKey;

    @Column(name = "user_account_id", nullable = false)
    private Long userId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Cv(Long userId, String fileName, String content, String storageKey) {
        this.publicId = UUID.randomUUID();
        this.userId = userId;
        this.fileName = fileName;
        this.content = content;
        this.storageKey = storageKey;
    }
}
