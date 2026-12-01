package com.joblens.searchprocess.domain.service;

import com.joblens.analysis.api.AnalysisApi;
import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.cv.api.CvApi;
import com.joblens.offer.api.OfferApi;
import com.joblens.searchprocess.api.SearchProcessActivated;
import com.joblens.searchprocess.api.SearchProcessApi;
import com.joblens.searchprocess.api.SearchProcessCurrentState;
import com.joblens.searchprocess.domain.entity.SearchProcess;
import com.joblens.searchprocess.domain.entity.SearchProcessStatus;
import com.joblens.searchprocess.domain.exception.ConfigurationToAssignNotFoundException;
import com.joblens.searchprocess.domain.exception.CvToAssignNotFoundException;
import com.joblens.searchprocess.domain.exception.SearchProcessLimitReachedException;
import com.joblens.searchprocess.domain.exception.SearchProcessNotFoundException;
import com.joblens.searchprocess.domain.repository.SearchProcessRepository;
import com.joblens.searchprocess.infrastructure.SearchProcessProperties;
import com.joblens.searchprocess.web.dto.response.SearchProcessResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SearchProcessService implements SearchProcessApi {

    private final SearchProcessRepository searchProcessRepository;
    private final CvApi cvApi;
    private final ConfigurationApi configurationApi;
    private final OfferApi offerApi;
    private final AnalysisApi analysisApi;
    private final ApplicationEventPublisher eventPublisher;
    private final SearchProcessProperties searchProcessProperties;

    /**
     * @throws SearchProcessLimitReachedException if the user already has the maximum number of processes
     */
    @Transactional
    public SearchProcessResponse create(AuthenticatedUser authenticatedUser, String name, String description) {
        Long userId = authenticatedUser.id();
        // Held until commit, so a concurrent create by the same user counts after this one's insert is visible.
        searchProcessRepository.lockByUserId(userId);
        if (searchProcessRepository.countByUserId(userId) >= searchProcessProperties.maxPerUser()) {
            throw new SearchProcessLimitReachedException();
        }
        SearchProcess savedSearchProcess = searchProcessRepository.save(
                new SearchProcess(userId, name.strip(), normalizeDescription(description)));
        return toResponse(savedSearchProcess);
    }

    public List<SearchProcessResponse> list(AuthenticatedUser authenticatedUser) {
        return searchProcessRepository.findByUserIdOrderByCreatedAtDesc(authenticatedUser.id()).stream()
                .map(this::toResponse)
                .toList();
    }

    public SearchProcessResponse get(AuthenticatedUser authenticatedUser, UUID publicId) {
        return toResponse(findOwnedSearchProcess(authenticatedUser, publicId));
    }

    @Transactional
    public SearchProcessResponse update(AuthenticatedUser authenticatedUser, UUID publicId, String name,
                                        String description) {
        SearchProcess searchProcess = findOwnedSearchProcess(authenticatedUser, publicId);
        searchProcess.update(name.strip(), normalizeDescription(description));
        // The response needs the updatedAt that @UpdateTimestamp only generates at flush time.
        searchProcessRepository.flush();
        return toResponse(searchProcess);
    }

    @Transactional
    public SearchProcessResponse pause(AuthenticatedUser authenticatedUser, UUID publicId) {
        SearchProcess searchProcess = findOwnedSearchProcess(authenticatedUser, publicId);
        searchProcess.pause();
        // The response needs the updatedAt that @UpdateTimestamp only generates at flush time.
        searchProcessRepository.flush();
        return toResponse(searchProcess);
    }

    @Transactional
    public SearchProcessResponse resume(AuthenticatedUser authenticatedUser, UUID publicId) {
        SearchProcess searchProcess = findOwnedSearchProcess(authenticatedUser, publicId);
        searchProcess.resume();
        // The response needs the updatedAt that @UpdateTimestamp only generates at flush time.
        searchProcessRepository.flush();
        return toResponse(searchProcess);
    }

    @Transactional
    public SearchProcessResponse assignCv(AuthenticatedUser authenticatedUser, UUID publicId, UUID cvPublicId) {
        SearchProcess searchProcess = findOwnedSearchProcess(authenticatedUser, publicId);
        Long cvId = cvApi.findOwnedCvIdByUser(cvPublicId, authenticatedUser.id())
                .orElseThrow(CvToAssignNotFoundException::new);
        searchProcess.assignCv(cvId);
        // The response needs the updatedAt that @UpdateTimestamp only generates at flush time.
        searchProcessRepository.flush();
        return toResponse(searchProcess);
    }

    @Transactional
    public SearchProcessResponse assignConfiguration(AuthenticatedUser authenticatedUser, UUID publicId,
                                                     UUID configurationPublicId) {
        SearchProcess searchProcess = findOwnedSearchProcess(authenticatedUser, publicId);
        Long configurationId = configurationApi
                .findOwnedConfigurationIdBySearchProcess(configurationPublicId, searchProcess.getId())
                .orElseThrow(ConfigurationToAssignNotFoundException::new);
        boolean firstConfiguration = searchProcess.getCurrentConfigurationId() == null;
        searchProcess.assignConfiguration(configurationId);
        // The response needs the updatedAt that @UpdateTimestamp only generates at flush time.
        searchProcessRepository.flush();
        if (firstConfiguration) {
            eventPublisher.publishEvent(new SearchProcessActivated(searchProcess.getId(), authenticatedUser.id()));
        }
        return toResponse(searchProcess);
    }

    @Transactional
    public void delete(AuthenticatedUser authenticatedUser, UUID publicId) {
        SearchProcess searchProcess = findOwnedSearchProcess(authenticatedUser, publicId);
        // Analyses go BEFORE the configurations: they reference them through configuration_id. The CV is
        // not touched: it belongs to the user. No ON DELETE CASCADE: every module deletes its own data manually.
        analysisApi.deleteAllForSearchProcesses(List.of(searchProcess.getId()));
        offerApi.deleteAllForSearchProcesses(List.of(searchProcess.getId()));
        // Breaks the foreign key cycle with configuration before its rows are deleted.
        searchProcess.clearCurrentConfiguration();
        // Explicit flush as a safeguard: the configuration repository's delete already flushes automatically.
        searchProcessRepository.flush();
        configurationApi.deleteAllForSearchProcesses(List.of(searchProcess.getId()));
        searchProcessRepository.delete(searchProcess);
    }

    @Override
    @Transactional
        public void deleteAllForUser(Long userId) {
        List<Long> searchProcessIds = searchProcessRepository.findIdsByUserId(userId);
        // Analyses go BEFORE the configurations, in the same order as in delete. The CV is not touched here:
        // the cv module's deleteAllForUser removes it. No ON DELETE CASCADE: every module deletes its own
        // data manually.
        analysisApi.deleteAllForSearchProcesses(searchProcessIds);
        offerApi.deleteAllForSearchProcesses(searchProcessIds);
        // Breaks the foreign key cycle with configuration before its rows are deleted. A bulk update
        // runs against the database immediately, so no flush is needed.
        searchProcessRepository.clearCurrentConfigurationByUserId(userId);
        configurationApi.deleteAllForSearchProcesses(searchProcessIds);
        searchProcessRepository.deleteAllByUserId(userId);
    }

    @Override
    public Optional<Long> findOwnedSearchProcessIdByUser(UUID publicId, Long userId) {
        return searchProcessRepository.findIdByPublicIdAndUserId(publicId, userId);
    }

    @Override
    public Optional<SearchProcessCurrentState> findCurrentStateById(Long searchProcessId) {
        return searchProcessRepository.findById(searchProcessId)
                .map(searchProcess -> new SearchProcessCurrentState(
                        searchProcess.getStatus() == SearchProcessStatus.ACTIVE,
                        searchProcess.getCurrentConfigurationId(),
                        searchProcess.getCvId()));
    }

    @Override
    public List<Long> findActiveProcessIds() {
        return searchProcessRepository.findIdsByStatusOrderById(SearchProcessStatus.ACTIVE);
    }

    private SearchProcess findOwnedSearchProcess(AuthenticatedUser authenticatedUser, UUID publicId) {
        return searchProcessRepository.findByPublicIdAndUserId(publicId, authenticatedUser.id())
                .orElseThrow(SearchProcessNotFoundException::new);
    }

    private String normalizeDescription(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        return description.strip();
    }

    private SearchProcessResponse toResponse(SearchProcess searchProcess) {
        Long cvId = searchProcess.getCvId();
        // A missing CV is not expected: the cv_id foreign key guarantees it exists.
        UUID cvPublicId = cvId == null ? null : cvApi.findPublicIdById(cvId).orElse(null);
        Long currentConfigurationId = searchProcess.getCurrentConfigurationId();
        // A missing configuration is not expected: the current_configuration_id foreign key guarantees it exists.
        UUID currentConfigurationPublicId = currentConfigurationId == null
                ? null
                : configurationApi.findPublicIdById(currentConfigurationId).orElse(null);
        return new SearchProcessResponse(
                searchProcess.getPublicId(),
                searchProcess.getName(),
                searchProcess.getDescription(),
                searchProcess.getStatus(),
                currentConfigurationPublicId,
                cvPublicId,
                searchProcess.getCreatedAt(),
                searchProcess.getUpdatedAt());
    }
}
