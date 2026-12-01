package com.joblens.analysis.domain.service;

import com.joblens.analysis.domain.entity.Analysis;
import com.joblens.analysis.web.dto.response.AnalysisResponse;
import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.cv.api.CvReference;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface AnalysisMapper {

    @Mapping(target = "configurationPublicId", source = "configuration.publicId")
    @Mapping(target = "configurationName", source = "configuration.name")
    @Mapping(target = "cvPublicId", source = "cv.publicId")
    @Mapping(target = "cvFileName", source = "cv.fileName")
    @Mapping(target = "result", source = "analysis.result")
    @Mapping(target = "analyzedAt", source = "analysis.createdAt")
    AnalysisResponse toResponse(Analysis analysis, ConfigurationReference configuration, CvReference cv);
}
