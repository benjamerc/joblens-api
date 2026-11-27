/**
 * Groq implementations of the offer domain ports. This package is the only place that knows Groq: the rest of the
 * application depends on {@link com.joblens.offer.domain.normalization.OfferNormalizer OfferNormalizer} and
 * {@link com.joblens.offer.domain.scoring.OfferScorer OfferScorer} only.
 *
 * <ul>
 *   <li>{@link GroqClient} sends one request to Groq's OpenAI-compatible chat completions API (system instruction,
 *       user prompt, strict JSON schema, reasoning effort) and returns the JSON content of the answer. It retries
 *       only on HTTP 429 (see Errors); any failure is thrown as {@link com.joblens.offer.domain.exception.LlmClientException LlmClientException}.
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
 *
 * <h2>API contract</h2>
 * <p>Built from the code of this package and from Groq's documentation. The envelope is the JSON object in the
 * response body; the content is the text the model wrote, carried inside the envelope.
 * <ul>
 *   <li>{@link GroqClient#complete} sends {@code POST /chat/completions} with
 *       {@code Authorization: Bearer <api key>} and a JSON body.</li>
 *   <li>Request ({@link com.joblens.offer.infrastructure.groq.dto.GroqChatRequest GroqChatRequest}), always the
 *       same four fields:
 *     <ul>
 *       <li>{@code model}: the id of the model that answers.</li>
 *       <li>{@code messages}: two entries, a {@code system} one with the caller's fixed instruction and a
 *           {@code user} one with the prompt for one offer. No earlier messages are sent, so each call stands
 *           alone.</li>
 *       <li>{@code response_format}: type {@code json_schema}, with {@code "strict": true} and the caller's
 *           schema. A JSON schema describes the properties a JSON value must have and their types.</li>
 *       <li>{@code reasoning_effort}: the level of effort the model puts into reasoning. The gpt-oss models
 *           accept {@code low}, {@code medium} and {@code high}; Groq rejects other values with HTTP 400.</li>
 *     </ul>
 *   </li>
 *   <li>Strict mode: Groq guarantees that the answer always matches the schema and is valid JSON. For that, the
 *       schema must list every property in {@code required} and set {@code "additionalProperties": false} on
 *       every object. Both models JobLens uses support strict mode.</li>
 *   <li>Response ({@link com.joblens.offer.infrastructure.groq.dto.GroqChatResponse GroqChatResponse}): the
 *       envelope has a {@code choices} list. JobLens reads only the first choice, because Groq returns one per
 *       request. Its {@code message.content} is the content: a JSON string that follows the schema, returned as
 *       it is for the caller to parse.</li>
 *   <li>{@code finish_reason}: each choice has one. JobLens accepts only {@code "stop"}; any other value is
 *       treated as an unfinished answer, and the call fails.</li>
 *   <li>Errors: any status outside 200-299 comes with a body like
 *       {@code {"error": {"message": "...", "type": "invalid_request_error"}}}. Groq documents, among others,
 *       400 (invalid syntax), 401 (missing or invalid credentials), 413 (body too large), 422 (well-formed but
 *       not processable), 429 (too many requests in a given time), 500 (server error) and 503 (server not ready,
 *       for example in maintenance). Every error, a timeout included, reaches the caller as
 *       {@code LlmClientException} with the status and the body in the message. Only 429 is retried, up to
 *       {@code max-attempts} attempts in total, waiting {@code Retry-After} seconds or else the next of
 *       {@code retry-delays}; a wait above {@code max-retry-delay} (for example a daily limit) fails at once.</li>
 *   <li>Unknown fields: the response records skip every field they do not declare, such as {@code usage} or the
 *       model's {@code reasoning}, so extra or new fields do not break the parsing.</li>
 * </ul>
 */
package com.joblens.offer.infrastructure.groq;
