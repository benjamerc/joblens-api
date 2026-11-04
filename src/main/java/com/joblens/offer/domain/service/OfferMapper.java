package com.joblens.offer.domain.service;

import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.web.dto.response.OfferDetailResponse;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface OfferMapper {

    @Mapping(target = "publicId", source = "offer.publicId")
    @Mapping(target = "receivedAt", source = "searchProcessOffer.createdAt")
    @Mapping(target = "score", source = "searchProcessOffer.score")
    @Mapping(target = "unread", source = "searchProcessOffer.unread")
    @Mapping(target = "configurationPublicId", source = "configuration.publicId")
    @Mapping(target = "configurationName", source = "configuration.name")
    OfferSummaryResponse toSummary(Offer offer, SearchProcessOffer searchProcessOffer,
                                   ConfigurationReference configuration);

    @Mapping(target = "publicId", source = "offer.publicId")
    @Mapping(target = "receivedAt", source = "searchProcessOffer.createdAt")
    @Mapping(target = "score", source = "searchProcessOffer.score")
    @Mapping(target = "unread", source = "searchProcessOffer.unread")
    @Mapping(target = "configurationPublicId", source = "configuration.publicId")
    @Mapping(target = "configurationName", source = "configuration.name")
    OfferDetailResponse toDetail(Offer offer, SearchProcessOffer searchProcessOffer,
                                 ConfigurationReference configuration);
}
