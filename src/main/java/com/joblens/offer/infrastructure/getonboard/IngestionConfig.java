package com.joblens.offer.infrastructure.getonboard;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables the async listener and the periodic cycle of the ingestion. Both beans also need
 * {@code app.offer.ingestion.enabled} to be true. The offer cleanup job ({@code OfferCleanupScheduler}) also relies
 * on this {@code @EnableScheduling}.
 */
@Configuration
@EnableAsync
@EnableScheduling
public class IngestionConfig {
}
