package com.joblens.offer.domain.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "search_process_offer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SearchProcessOffer {

    @EmbeddedId
    private SearchProcessOfferId id;

    @Column(name = "score", nullable = false, precision = 5, scale = 2)
    private BigDecimal score;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "is_unread", nullable = false)
    private boolean unread = true;

    public SearchProcessOffer(Long searchProcessId, Long offerId, Long configurationId, BigDecimal score) {
        this.id = new SearchProcessOfferId(searchProcessId, offerId, configurationId);
        this.score = score;
    }

    public void markAsRead() {
        this.unread = false;
    }
}
