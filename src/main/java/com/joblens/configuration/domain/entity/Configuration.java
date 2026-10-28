package com.joblens.configuration.domain.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "configuration")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Configuration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_id", nullable = false, unique = true, updatable = false)
    private UUID publicId;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "job_position", nullable = false, length = 255)
    private String jobPosition;

    @Column(name = "excluded_keywords", columnDefinition = "TEXT")
    private String excludedKeywords;

    @Column(name = "technologies", columnDefinition = "TEXT")
    private String technologies;

    @Column(name = "experience", length = 100)
    private String experience;

    @Column(name = "location", length = 255)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(name = "work_mode", length = 50)
    private WorkMode workMode;

    @Column(name = "search_process_id", nullable = false)
    private Long searchProcessId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Configuration(Long searchProcessId, String name, String description, String jobPosition,
                         String excludedKeywords, String technologies, String experience, String location,
                         WorkMode workMode) {
        this.publicId = UUID.randomUUID();
        this.searchProcessId = searchProcessId;
        this.name = name;
        this.description = description;
        this.jobPosition = jobPosition;
        this.excludedKeywords = excludedKeywords;
        this.technologies = technologies;
        this.experience = experience;
        this.location = location;
        this.workMode = workMode;
    }
}
