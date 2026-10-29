package com.joblens.searchprocess.domain.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "search_process")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SearchProcess {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_id", nullable = false, unique = true, updatable = false)
    private UUID publicId;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SearchProcessStatus status;

    @Column(name = "user_account_id", nullable = false)
    private Long userId;

    // Optional; not set in the constructor, associated after the process is created.
    @Column(name = "current_configuration_id")
    private Long currentConfigurationId;

    // Optional; not set in the constructor, associated after the process is created.
    @Column(name = "cv_id")
    private Long cvId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public SearchProcess(Long userId, String name, String description) {
        this.publicId = UUID.randomUUID();
        this.userId = userId;
        this.name = name;
        this.description = description;
        this.status = SearchProcessStatus.ACTIVE;
    }

    public void update(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public void pause() {
        this.status = SearchProcessStatus.PAUSED;
    }

    public void resume() {
        this.status = SearchProcessStatus.ACTIVE;
    }

    public void assignCv(Long cvId) {
        this.cvId = cvId;
    }

    public void assignConfiguration(Long configurationId) {
        this.currentConfigurationId = configurationId;
    }

    public void clearCurrentConfiguration() {
        this.currentConfigurationId = null;
    }
}
