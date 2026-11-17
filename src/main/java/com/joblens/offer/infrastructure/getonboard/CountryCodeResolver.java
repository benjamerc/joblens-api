package com.joblens.offer.infrastructure.getonboard;

import lombok.experimental.UtilityClass;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@UtilityClass
class CountryCodeResolver {

    private final List<Locale> NAME_LANGUAGES = List.of(Locale.of("es"), Locale.ENGLISH);
    private final Map<String, String> CODES_BY_NAME = buildCodesByName();

    Optional<String> resolve(String location) {
        if (location == null || location.isBlank()) {
            return Optional.empty();
        }
        String[] parts = location.split(",");
        for (int i = parts.length - 1; i >= 0; i--) {
            String code = CODES_BY_NAME.get(normalize(parts[i]));
            if (code != null) {
                return Optional.of(code);
            }
        }
        return Optional.empty();
    }

    private Map<String, String> buildCodesByName() {
        Map<String, String> codesByName = new HashMap<>();
        for (String code : Locale.getISOCountries()) {
            Locale country = Locale.of("", code);
            for (Locale language : NAME_LANGUAGES) {
                codesByName.putIfAbsent(normalize(country.getDisplayCountry(language)), code.toLowerCase(Locale.ROOT));
            }
        }
        return Map.copyOf(codesByName);
    }

    private String normalize(String text) {
        String withoutAccents = Normalizer.normalize(text.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return withoutAccents.toLowerCase(Locale.ROOT);
    }
}
