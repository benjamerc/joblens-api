package com.joblens.offer.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class SearchProcessOfferId implements Serializable {

    @Column(name = "search_process_id", nullable = false, updatable = false)
    private Long searchProcessId;

    @Column(name = "offer_id", nullable = false, updatable = false)
    private Long offerId;

    @Column(name = "configuration_id", nullable = false, updatable = false)
    private Long configurationId;
}
