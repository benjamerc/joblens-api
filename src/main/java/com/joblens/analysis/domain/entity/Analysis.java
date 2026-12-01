package com.joblens.analysis.domain.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

import java.time.Instant;

/**
 * The analysis of an offer in a search process, made with the process's configuration and CV at the
 * time. The key is (search process, offer, configuration, CV), so there is at most one analysis per
 * combination. Immutable once created.
 */
@Entity
@Table(name = "analysis")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Analysis implements Persistable<AnalysisId> {

    @EmbeddedId
    private AnalysisId id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result", nullable = false, updatable = false)
    private AnalysisResult result;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // The id is assigned, so without this save() would merge a new row over an existing one with the same key.
    @Transient
    private boolean isNew = true;

    public Analysis(Long searchProcessId, Long offerId, Long configurationId, Long cvId, AnalysisResult result) {
        this.id = new AnalysisId(searchProcessId, offerId, configurationId, cvId);
        this.result = result;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }
}
