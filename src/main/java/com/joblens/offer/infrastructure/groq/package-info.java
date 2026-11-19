/**
 * Groq implementations of the offer domain ports. This package is the only place that knows Groq: the rest of the
 * application depends on {@link com.joblens.offer.domain.normalization.OfferNormalizer OfferNormalizer} and
 * {@link com.joblens.offer.domain.scoring.OfferScorer OfferScorer} only.
 *
 * <ul>
 *   <li>{@link GroqClient} sends one request to Groq's OpenAI-compatible chat completions API (system instruction,
 *       user prompt, strict JSON schema, reasoning effort) and returns the JSON content of the answer. No retries;
 *       any failure is thrown as {@link com.joblens.offer.domain.exception.LlmClientException LlmClientException}.
 *       </li>
 *   <li>{@link GroqOfferNormalizer} completes the experience and location of an offer with {@code model}.</li>
 *   <li>{@link GroqOfferScorer} scores an offer from 0 to 100 against the search criteria, with a short Spanish
 *       justification, using {@code scoring-model}.</li>
 *   <li>Both send null or blank values as {@code (none)}, cut the description sent in the prompt at 6000
 *       characters, and throw {@code LlmClientException} when the answer breaks the column limits or the score
 *       range.</li>
 * </ul>
 *
 * <h2>Configuration</h2>
 * <p>{@link GroqProperties} binds {@code app.offer.groq.*} from {@code application.yaml}, with two models:
 * {@code model} for normalization and {@code scoring-model} for scoring. The API key comes from
 * {@code GROQ_API_KEY}. {@link GroqConfig} builds a RestClient that is not a default candidate, so injecting a
 * RestClient by type still resolves to the Get on Board one.
 */
package com.joblens.offer.infrastructure.groq;
