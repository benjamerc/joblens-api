package com.joblens.offer.domain.service;

import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.web.dto.response.OfferDetailResponse;
import com.joblens.offer.web.dto.response.OfferEvaluationResponse;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface OfferMapper {

    @Mapping(target = "publicId", source = "offer.publicId")
    @Mapping(target = "receivedAt", source = "searchProcessOffer.createdAt")
    @Mapping(target = "score", source = "searchProcessOffer.score")
    @Mapping(target = "justification", source = "searchProcessOffer.justification")
    @Mapping(target = "unread", source = "searchProcessOffer.unread")
    @Mapping(target = "configurationPublicId", source = "configuration.publicId")
    @Mapping(target = "configurationName", source = "configuration.name")
    @Mapping(target = "favourite", source = "favourite")
    OfferSummaryResponse toSummary(Offer offer, SearchProcessOffer searchProcessOffer,
                                   ConfigurationReference configuration, boolean favourite);

    @Mapping(target = "publicId", source = "offer.publicId")
    @Mapping(target = "receivedAt", source = "searchProcessOffer.createdAt")
    @Mapping(target = "score", source = "searchProcessOffer.score")
    @Mapping(target = "justification", source = "searchProcessOffer.justification")
    @Mapping(target = "configurationPublicId", source = "configuration.publicId")
    @Mapping(target = "configurationName", source = "configuration.name")
    @Mapping(target = "favourite", source = "favourite")
    @Mapping(target = "evaluations", source = "evaluations")
    OfferDetailResponse toDetail(Offer offer, SearchProcessOffer searchProcessOffer,
                                 ConfigurationReference configuration, boolean favourite,
                                 List<OfferEvaluationResponse> evaluations);

    @Mapping(target = "configurationPublicId", source = "configuration.publicId")
    @Mapping(target = "configurationName", source = "configuration.name")
    @Mapping(target = "score", source = "searchProcessOffer.score")
    @Mapping(target = "justification", source = "searchProcessOffer.justification")
    @Mapping(target = "evaluatedAt", source = "searchProcessOffer.createdAt")
    OfferEvaluationResponse toEvaluation(SearchProcessOffer searchProcessOffer, ConfigurationReference configuration);
}
