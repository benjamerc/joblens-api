package com.joblens.offer.domain.service;

import org.springframework.data.domain.Sort;

import java.util.Arrays;
import java.util.Optional;

/**
 * Order of the offer listing of a search process. Each {@link Field} is mapped to a fixed query
 * property, so the order never uses client input directly.
 * <p>
 * Ties are always broken in the same order, whatever the requested direction: by received date
 * descending (unless that is already the sorted field) and then by offer id descending.
 *
 * @param field     the field to sort by
 * @param direction the direction of {@code field}
 */
public record OfferSort(Field field, Sort.Direction direction) {

    private static final String RECEIVED_AT_PROPERTY = "spo.createdAt";
    private static final String OFFER_ID_PROPERTY = "o.id";

    public enum Field {
        RECEIVED_AT("receivedAt", RECEIVED_AT_PROPERTY),
        PUBLICATION_DATE("publicationDate", "o.publicationDate"),
        SCORE("score", "spo.score");

        private final String paramName;
        private final String property;

        Field(String paramName, String property) {
            this.paramName = paramName;
            this.property = property;
        }

        /**
         * Returns the field whose request parameter name is {@code paramName} (case-sensitive).
         */
        public static Optional<Field> fromParamName(String paramName) {
            return Arrays.stream(values())
                    .filter(field -> field.paramName.equals(paramName))
                    .findFirst();
        }
    }

    /**
     * Returns the query order: the requested field and direction, followed by the fixed tie-breakers.
     */
    public Sort toSort() {
        Sort sort = Sort.by(direction, field.property);
        // Ties on score or publication date go to the most recently received evaluation.
        if (field != Field.RECEIVED_AT) {
            sort = sort.and(Sort.by(Sort.Direction.DESC, RECEIVED_AT_PROPERTY));
        }
        // Last resort so the order is always fully determined (needed for stable pagination).
        return sort.and(Sort.by(Sort.Direction.DESC, OFFER_ID_PROPERTY));
    }
}
