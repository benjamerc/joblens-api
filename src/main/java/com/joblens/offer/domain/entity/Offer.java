package com.joblens.offer.domain.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "offer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Offer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_id", nullable = false, unique = true, updatable = false)
    private UUID publicId;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "url", nullable = false, unique = true, length = 500)
    private String url;

    @Column(name = "technologies", nullable = false, columnDefinition = "TEXT")
    private String technologies;

    @Column(name = "experience", nullable = false, length = 100)
    private String experience;

    @Column(name = "location", nullable = false, length = 255)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(name = "work_mode", nullable = false, length = 50)
    private WorkMode workMode;

    @Column(name = "job_platform", nullable = false, length = 100)
    private String jobPlatform;

    @Column(name = "advertiser", nullable = false, length = 255)
    private String advertiser;

    @Column(name = "publication_date", nullable = false)
    private Instant publicationDate;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Offer(String title, String description, String url, String technologies, String experience,
                 String location, WorkMode workMode, String jobPlatform, String advertiser,
                 Instant publicationDate) {
        this.publicId = UUID.randomUUID();
        this.title = title;
        this.description = description;
        this.url = url;
        this.technologies = technologies;
        this.experience = experience;
        this.location = location;
        this.workMode = workMode;
        this.jobPlatform = jobPlatform;
        this.advertiser = advertiser;
        this.publicationDate = publicationDate;
    }

    public void completeNormalization(String experience, String location) {
        this.experience = experience;
        this.location = location;
    }
}
