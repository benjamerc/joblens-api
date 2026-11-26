package com.joblens.offer.infrastructure.getonboard;

import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.normalization.NormalizationHints;
import com.joblens.offer.infrastructure.getonboard.dto.GetOnBoardJob;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class GetOnBoardJobMapperTest {

    private static final String DESCRIPTION = "<p>Buscamos un desarrollador Java.</p><ul><li>Spring Boot</li><li>Docker</li></ul>";
    private static final String FUNCTIONS = "<p>Construir servicios con Spring Boot.</p>";
    private static final String DESIRABLE = "<p>Experiencia con Kubernetes.</p>";
    private static final Long PUBLISHED_AT = 1793993376L;
    private static final GetOnBoardJob.ToMany TAGS = toMany(named("Java"), named("React"), named("Spring Boot"));
    private static final GetOnBoardJob.ToOne COMPANY = toOne(named("SONDA"));

    private final GetOnBoardJobMapper mapper = new GetOnBoardJobMapper();

    @Test
    void toOffer_fullJob_mapsAllFields() {
        Offer offer = mapper.toOffer(job("hybrid", PUBLISHED_AT, TAGS, COMPANY));

        assertThat(offer).extracting(
                        Offer::getTitle, Offer::getDescription, Offer::getUrl, Offer::getTechnologies,
                        Offer::getExperience, Offer::getLocation, Offer::getWorkMode, Offer::getJobPlatform,
                        Offer::getAdvertiser, Offer::getPublicationDate)
                .containsExactly(
                        "Desarrollador Java",
                        "Buscamos un desarrollador Java.\n- Spring Boot\n- Docker\n\n"
                                + "Construir servicios con Spring Boot.\n\n"
                                + "Experiencia con Kubernetes.",
                        "https://www.getonbrd.com/jobs/desarrollador-java-sonda-santiago",
                        "Java, React, Spring Boot",
                        null,
                        null,
                        WorkMode.HYBRID,
                        "Get on Board",
                        "SONDA",
                        Instant.parse("2026-11-06T19:29:36Z"));
    }

    // description

    @Test
    void toOffer_allTextFields_joinsDescriptionFunctionsDesirableWithOneBlankLine() {
        Offer offer = mapper.toOffer(jobWithTexts("<p>Sobre el puesto.</p>",
                "<ul><li>Diseñar APIs</li><li>Revisar código</li></ul>", "<h3>Deseable</h3><p>Kafka</p>"));

        assertThat(offer.getDescription())
                .isEqualTo("Sobre el puesto.\n\n- Diseñar APIs\n- Revisar código\n\nDeseable\nKafka");
    }

    @ParameterizedTest
    @MethodSource("onlyOneTextField")
    void toOffer_onlyOneTextField_usesOnlyThatPart(String description, String functions, String desirable,
                                                    String expectedDescription) {
        Offer offer = mapper.toOffer(jobWithTexts(description, functions, desirable));

        assertThat(offer.getDescription()).isEqualTo(expectedDescription);
    }

    private static Stream<Arguments> onlyOneTextField() {
        return Stream.of(
                Arguments.of("<p>Sobre el puesto.</p>", null, "", "Sobre el puesto."),
                Arguments.of(null, "<p>Diseñar APIs.</p>", "  ", "Diseñar APIs."),
                Arguments.of("<p></p>", null, "<p>Kafka.</p>", "Kafka.")
        );
    }

    @ParameterizedTest
    @MethodSource("functionsOrDesirableMissing")
    void toOffer_functionsOrDesirableMissing_skipsItWithoutExtraBlankLines(String functions, String desirable,
                                                                           String expectedDescription) {
        Offer offer = mapper.toOffer(jobWithTexts("<p>Sobre el puesto.</p>", functions, desirable));

        assertThat(offer.getDescription()).isEqualTo(expectedDescription);
    }

    private static Stream<Arguments> functionsOrDesirableMissing() {
        return Stream.of(
                Arguments.of(null, "<p>Kafka.</p>", "Sobre el puesto.\n\nKafka."),
                Arguments.of("<p>&nbsp;</p><br>", "<p>Kafka.</p>", "Sobre el puesto.\n\nKafka."),
                Arguments.of("<p>Diseñar APIs.</p>", null, "Sobre el puesto.\n\nDiseñar APIs.")
        );
    }

    @ParameterizedTest
    @MethodSource("emptyTextFields")
    void toOffer_allTextFieldsEmpty_returnsEmptyDescription(String description, String functions, String desirable) {
        Offer offer = mapper.toOffer(jobWithTexts(description, functions, desirable));

        assertThat(offer.getDescription()).isEmpty();
    }

    private static Stream<Arguments> emptyTextFields() {
        return Stream.of(
                Arguments.of(null, null, null),
                Arguments.of("", "   ", "<p></p><br>")
        );
    }

    @Test
    void toOffer_projectsAndBenefits_areLeftOutOfDescription() {
        Offer offer = mapper.toOffer(job("hybrid", PUBLISHED_AT, TAGS, COMPANY));

        assertThat(offer.getDescription()).doesNotContain("Proyectos de banca.", "Seguro de salud.");
    }

    // work mode

    @ParameterizedTest
    @MethodSource("remoteModalities")
    void toOffer_remoteModality_mapsToWorkMode(String remoteModality, WorkMode expectedWorkMode) {
        Offer offer = mapper.toOffer(job(remoteModality, PUBLISHED_AT, TAGS, COMPANY));

        assertThat(offer.getWorkMode()).isEqualTo(expectedWorkMode);
    }

    private static Stream<Arguments> remoteModalities() {
        return Stream.of(
                Arguments.of("fully_remote", WorkMode.REMOTE),
                Arguments.of("remote_local", WorkMode.REMOTE),
                Arguments.of("hybrid", WorkMode.HYBRID),
                Arguments.of("no_remote", WorkMode.ONSITE),
                Arguments.of(null, WorkMode.UNKNOWN),
                Arguments.of("temporarily_remote", WorkMode.UNKNOWN)
        );
    }

    // advertiser

    @ParameterizedTest
    @MethodSource("companiesWithoutName")
    void toOffer_companyWithoutName_usesUnknownAdvertiser(GetOnBoardJob.ToOne company) {
        Offer offer = mapper.toOffer(job("hybrid", PUBLISHED_AT, TAGS, company));

        assertThat(offer.getAdvertiser()).isEqualTo("Unknown");
    }

    private static Stream<GetOnBoardJob.ToOne> companiesWithoutName() {
        return Stream.of(
                null,
                toOne(null),
                toOne(new GetOnBoardJob.NamedResource(null)),
                toOne(named(null)),
                toOne(named("  "))
        );
    }

    @Test
    void toOffer_companyNameWithSurroundingSpaces_trimsIt() {
        Offer offer = mapper.toOffer(job("hybrid", PUBLISHED_AT, TAGS, toOne(named("  SONDA \t"))));

        assertThat(offer.getAdvertiser()).isEqualTo("SONDA");
    }

    // technologies

    @ParameterizedTest
    @MethodSource("tagsWithoutNames")
    void toOffer_noTagNames_returnsEmptyTechnologies(GetOnBoardJob.ToMany tags) {
        Offer offer = mapper.toOffer(job("hybrid", PUBLISHED_AT, tags, COMPANY));

        assertThat(offer.getTechnologies()).isEmpty();
    }

    private static Stream<GetOnBoardJob.ToMany> tagsWithoutNames() {
        return Stream.of(
                null,
                new GetOnBoardJob.ToMany(null),
                toMany()
        );
    }

    @Test
    void toOffer_tagsWithMissingNames_skipsThem() {
        GetOnBoardJob.ToMany tags = toMany(named("Java"), null, new GetOnBoardJob.NamedResource(null), named(null),
                named("Docker"));

        Offer offer = mapper.toOffer(job("hybrid", PUBLISHED_AT, tags, COMPANY));

        assertThat(offer.getTechnologies()).isEqualTo("Java, Docker");
    }

    @Test
    void toOffer_onlyBlankTagNames_returnsEmptyTechnologies() {
        GetOnBoardJob.ToMany tags = toMany(named(""), named("   "), named("\t"));

        Offer offer = mapper.toOffer(job("hybrid", PUBLISHED_AT, tags, COMPANY));

        assertThat(offer.getTechnologies()).isEmpty();
    }

    @Test
    void toOffer_blankTagNamesMixedWithValidOnes_skipsBlankOnes() {
        GetOnBoardJob.ToMany tags = toMany(named(" "), named("Java"), named(""), named("Docker"), named("  "));

        Offer offer = mapper.toOffer(job("hybrid", PUBLISHED_AT, tags, COMPANY));

        assertThat(offer.getTechnologies()).isEqualTo("Java, Docker");
    }

    @Test
    void toOffer_tagNamesWithSurroundingSpaces_trimsThem() {
        GetOnBoardJob.ToMany tags = toMany(named("  Java "), named("Spring Boot\t"), named(" Docker"));

        Offer offer = mapper.toOffer(job("hybrid", PUBLISHED_AT, tags, COMPANY));

        assertThat(offer.getTechnologies()).isEqualTo("Java, Spring Boot, Docker");
    }

    // publication date

    @Test
    void toOffer_nullPublishedAt_leavesPublicationDateNull() {
        Offer offer = mapper.toOffer(job("hybrid", null, TAGS, COMPANY));

        assertThat(offer.getPublicationDate()).isNull();
    }

    // normalization hints

    @Test
    void toNormalizationHints_seniorityAndCountries_returnsBoth() {
        NormalizationHints hints = mapper.toNormalizationHints(jobWithHints(toOne(named("Semi Senior")), List.of("Chile")));

        assertThat(hints).isEqualTo(new NormalizationHints("Semi Senior", List.of("Chile"), List.of()));
    }

    @Test
    void toNormalizationHints_seniorityWithSurroundingSpaces_trimsIt() {
        NormalizationHints hints = mapper.toNormalizationHints(jobWithHints(toOne(named("  Senior \t")), List.of("Chile")));

        assertThat(hints.seniority()).isEqualTo("Senior");
    }

    @ParameterizedTest
    @MethodSource("senioritiesWithoutName")
    void toNormalizationHints_seniorityWithoutName_returnsNullSeniority(GetOnBoardJob.ToOne seniority) {
        NormalizationHints hints = mapper.toNormalizationHints(jobWithHints(seniority, List.of("Chile")));

        assertThat(hints.seniority()).isNull();
    }

    private static Stream<GetOnBoardJob.ToOne> senioritiesWithoutName() {
        return Stream.of(
                null,
                toOne(null),
                toOne(new GetOnBoardJob.NamedResource(null)),
                toOne(named(null)),
                toOne(named("  "))
        );
    }

    @Test
    void toNormalizationHints_onlyRemoteCountry_returnsEmptyCountries() {
        NormalizationHints hints = mapper.toNormalizationHints(jobWithHints(toOne(named("Senior")), List.of("Remote")));

        assertThat(hints.countries()).isEmpty();
    }

    @Test
    void toNormalizationHints_remoteMixedWithRealCountry_keepsOnlyRealCountry() {
        NormalizationHints hints = mapper.toNormalizationHints(
                jobWithHints(toOne(named("Senior")), List.of("Remote", "Chile")));

        assertThat(hints.countries()).containsExactly("Chile");
    }

    @Test
    void toNormalizationHints_lowercaseRemoteCountry_dropsIt() {
        NormalizationHints hints = mapper.toNormalizationHints(
                jobWithHints(toOne(named("Senior")), List.of(" remote ", "Chile")));

        assertThat(hints.countries()).containsExactly("Chile");
    }

    @Test
    void toNormalizationHints_nullCountries_returnsEmptyCountries() {
        NormalizationHints hints = mapper.toNormalizationHints(jobWithHints(toOne(named("Senior")), null));

        assertThat(hints.countries()).isEmpty();
    }

    @Test
    void toNormalizationHints_nullAndBlankCountries_dropsThem() {
        List<String> countries = Arrays.asList("Chile", null, "  ", "", " Argentina ");

        NormalizationHints hints = mapper.toNormalizationHints(jobWithHints(toOne(named("Senior")), countries));

        assertThat(hints.countries()).containsExactly("Chile", "Argentina");
    }

    @Test
    void toNormalizationHints_nullAttributes_returnsEmptyHints() {
        GetOnBoardJob job = new GetOnBoardJob("desarrollador-java-sonda-santiago", null, null);

        NormalizationHints hints = mapper.toNormalizationHints(job);

        assertThat(hints).isEqualTo(new NormalizationHints(null, List.of(), List.of()));
    }

    @Test
    void toNormalizationHints_tenantsAndRegions_addsTenantsToCountriesAndReturnsRegions() {
        NormalizationHints hints = mapper.toNormalizationHints(jobWithLocation(List.of("Remote"),
                toMany(named("Chile"), named(" Peru ")), toMany(named("South America"), named("Central America"))));

        assertThat(hints.countries()).containsExactly("Chile", "Peru");
        assertThat(hints.regions()).containsExactly("South America", "Central America");
    }

    @Test
    void toNormalizationHints_tenantAlsoInCountries_keepsItOnce() {
        NormalizationHints hints = mapper.toNormalizationHints(jobWithLocation(List.of("Chile"),
                toMany(named("Chile"), named("Argentina"), named("Argentina")), toMany(named("Europe"), named("Europe"))));

        assertThat(hints.countries()).containsExactly("Chile", "Argentina");
        assertThat(hints.regions()).containsExactly("Europe");
    }

    @ParameterizedTest
    @MethodSource("locationsWithoutNames")
    void toNormalizationHints_tenantsAndRegionsWithoutNames_returnsEmptyLists(GetOnBoardJob.ToMany location) {
        NormalizationHints hints = mapper.toNormalizationHints(jobWithLocation(List.of("Remote"), location, location));

        assertThat(hints.countries()).isEmpty();
        assertThat(hints.regions()).isEmpty();
    }

    private static Stream<GetOnBoardJob.ToMany> locationsWithoutNames() {
        return Stream.of(
                null,
                new GetOnBoardJob.ToMany(null),
                toMany(),
                // Shape of a relationship that was not expanded: {"id": 7, "type": "location_tenant"}.
                toMany(new GetOnBoardJob.NamedResource(null)),
                toMany(named(null)),
                toMany(named("  "))
        );
    }

    private static GetOnBoardJob jobWithHints(GetOnBoardJob.ToOne seniority, List<String> countries) {
        return jobWithHints(seniority, countries, null, null);
    }

    private static GetOnBoardJob jobWithLocation(List<String> countries, GetOnBoardJob.ToMany tenants,
                                                 GetOnBoardJob.ToMany regions) {
        return jobWithHints(toOne(named("Senior")), countries, tenants, regions);
    }

    private static GetOnBoardJob jobWithHints(GetOnBoardJob.ToOne seniority, List<String> countries,
                                              GetOnBoardJob.ToMany tenants, GetOnBoardJob.ToMany regions) {
        GetOnBoardJob.Attributes attributes = new GetOnBoardJob.Attributes(
                "Desarrollador Java", DESCRIPTION, null, FUNCTIONS, null, DESIRABLE, "hybrid", countries,
                PUBLISHED_AT, seniority, TAGS, COMPANY, tenants, regions);
        return new GetOnBoardJob("desarrollador-java-sonda-santiago", attributes,
                new GetOnBoardJob.Links("https://www.getonbrd.com/jobs/desarrollador-java-sonda-santiago"));
    }

    private static GetOnBoardJob job(String remoteModality, Long publishedAt, GetOnBoardJob.ToMany tags,
                                     GetOnBoardJob.ToOne company) {
        return job(DESCRIPTION, FUNCTIONS, DESIRABLE, remoteModality, publishedAt, tags, company);
    }

    private static GetOnBoardJob jobWithTexts(String description, String functions, String desirable) {
        return job(description, functions, desirable, "hybrid", PUBLISHED_AT, TAGS, COMPANY);
    }

    private static GetOnBoardJob job(String description, String functions, String desirable, String remoteModality,
                                     Long publishedAt, GetOnBoardJob.ToMany tags, GetOnBoardJob.ToOne company) {
        GetOnBoardJob.Attributes attributes = new GetOnBoardJob.Attributes(
                "Desarrollador Java",
                description,
                "<p>Proyectos de banca.</p>",
                functions,
                "<p>Seguro de salud.</p>",
                desirable,
                remoteModality,
                List.of("Chile"),
                publishedAt,
                toOne(named("Semi Senior")),
                tags,
                company,
                null,
                null);
        return new GetOnBoardJob("desarrollador-java-sonda-santiago", attributes,
                new GetOnBoardJob.Links("https://www.getonbrd.com/jobs/desarrollador-java-sonda-santiago"));
    }

    private static GetOnBoardJob.ToOne toOne(GetOnBoardJob.NamedResource resource) {
        return new GetOnBoardJob.ToOne(resource);
    }

    private static GetOnBoardJob.ToMany toMany(GetOnBoardJob.NamedResource... resources) {
        return new GetOnBoardJob.ToMany(Arrays.asList(resources));
    }

    private static GetOnBoardJob.NamedResource named(String name) {
        return new GetOnBoardJob.NamedResource(new GetOnBoardJob.NamedAttributes(name));
    }
}
