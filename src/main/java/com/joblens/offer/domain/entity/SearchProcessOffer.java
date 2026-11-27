package com.joblens.offer.domain.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.springframework.data.domain.Persistable;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * The evaluation of an offer in a search process: the score the offer got when it was compared
 * against the process's configuration. Each row is one evaluation, and it is also the link between
 * the offer and the process, created by the system when the offer is evaluated. The offer exists
 * independently of this link, so it can be evaluated in several processes.
 * <p>
 * The key is (search process, offer, configuration): the same offer can have one evaluation per
 * configuration it was compared with, which forms its evaluation history. The latest one is the
 * current evaluation.
 * <p>
 * It also stores the short justification of the score.
 */
@Entity
@Table(name = "search_process_offer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SearchProcessOffer implements Persistable<SearchProcessOfferId> {

    @EmbeddedId
    private SearchProcessOfferId id;

    @Column(name = "score", nullable = false, precision = 5, scale = 2)
    private BigDecimal score;

    @Column(name = "justification", nullable = false, length = 500)
    private String justification;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "is_unread", nullable = false)
    private boolean unread = true;

    // The id is assigned, so without this save() would merge a new row over an existing one with the same key.
    @Transient
    private boolean isNew = true;

    public SearchProcessOffer(Long searchProcessId, Long offerId, Long configurationId, BigDecimal score,
                              String justification) {
        this.id = new SearchProcessOfferId(searchProcessId, offerId, configurationId);
        this.score = score;
        this.justification = justification;
    }

    public void markAsRead() {
        this.unread = false;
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
