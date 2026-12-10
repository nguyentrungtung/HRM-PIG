package vn.hrmpig.identity.internal.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Demo data of the dev environment (TASK-050), read from the environment.
 *
 * @param demo {@code APP_SEED_DEMO}: seed on start when the database has no company yet
 * @param password {@code APP_SEED_PASSWORD}: password of every demo account (10–128 characters)
 */
@ConfigurationProperties("app.seed")
public record DevSeedProperties(boolean demo, String password) {}
