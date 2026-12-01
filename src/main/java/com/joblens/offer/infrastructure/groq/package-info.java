/**
 * Groq implementations of the offer domain ports. The rest of the offer module depends on
 * {@link com.joblens.offer.domain.normalization.OfferNormalizer OfferNormalizer} and
 * {@link com.joblens.offer.domain.scoring.OfferScorer OfferScorer} only. Both adapters call the shared
 * {@link com.joblens.infrastructure.llm.groq.GroqClient GroqClient}, whose package documents the Groq API contract,
 * the retries and the errors.
 *
 * <ul>
 *   <li>{@link GroqOfferNormalizer} completes the experience and location of an offer with {@code model}.</li>
 *   <li>{@link GroqOfferScorer} scores an offer from 0 to 100 against the search criteria, with a short Spanish
 *       justification, using {@code scoring-model}.</li>
 *   <li>Both send null or blank values as {@code (none)}, cut the description sent in the prompt at 6000
 *       characters, and throw {@link com.joblens.infrastructure.llm.LlmClientException LlmClientException} when the
 *       answer breaks the column limits or the score range.</li>
 * </ul>
 *
 * <h2>Configuration</h2>
 * <p>{@link OfferGroqProperties} binds {@code app.offer.groq.*} from {@code application.yaml}, with two models:
 * {@code model} for normalization and {@code scoring-model} for scoring. The connection, the API key and the retries
 * are configured under {@code app.groq.*}.
 */
package com.joblens.offer.infrastructure.groq;
