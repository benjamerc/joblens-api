package com.joblens.offer.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Key of {@link FavouriteOffer}: (search process, offer), so an offer is favourite at most once per process.
 */
@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class FavouriteOfferId implements Serializable {

    @Column(name = "search_process_id", nullable = false, updatable = false)
    private Long searchProcessId;

    @Column(name = "offer_id", nullable = false, updatable = false)
    private Long offerId;
}
