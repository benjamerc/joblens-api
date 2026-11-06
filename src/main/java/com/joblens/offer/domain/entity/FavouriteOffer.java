package com.joblens.offer.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/**
 * An offer the user marked as favourite in a search process. The mark belongs to the pair
 * (process, offer), not to an evaluation: it does not depend on which configuration the offer was
 * evaluated with (see {@link SearchProcessOffer}), and it is kept when the offer is evaluated again.
 * The row exists only while the offer is favourite; unmarking it deletes the row.
 */
@Entity
@Table(name = "favourite_offer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FavouriteOffer {

    @EmbeddedId
    private FavouriteOfferId id;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public FavouriteOffer(Long searchProcessId, Long offerId) {
        this.id = new FavouriteOfferId(searchProcessId, offerId);
    }
}
