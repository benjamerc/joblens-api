package com.joblens.offer.web.converter;

import com.joblens.offer.domain.service.OfferSort;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

/**
 * Converts the {@code sort} request parameter, {@code <field>[,<direction>]}, into an {@link OfferSort}.
 * The field is case-sensitive and must be one of {@link OfferSort.Field}. The direction is
 * {@code asc} or {@code desc} (case-insensitive) and defaults to {@code desc}.
 * <p>
 * An invalid value throws {@link IllegalArgumentException}, which Spring MVC reports as a
 * {@code MethodArgumentTypeMismatchException} (400 {@code INVALID_REQUEST_PARAMETER}).
 */
@Component
public class OfferSortConverter implements Converter<String, OfferSort> {

    @Override
    public OfferSort convert(String source) {
        String[] parts = source.split(",", -1);
        if (parts.length > 2) {
            throw new IllegalArgumentException("Invalid sort: " + source);
        }
        OfferSort.Field field = OfferSort.Field.fromParamName(parts[0])
                .orElseThrow(() -> new IllegalArgumentException("Invalid sort field: " + parts[0]));
        Sort.Direction direction = parts.length == 1 ? Sort.Direction.DESC : Sort.Direction.fromString(parts[1]);
        return new OfferSort(field, direction);
    }
}
