package vn.hrmpig.shared.internal.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Module listeners ({@code @ApplicationModuleListener}) run after commit on the application task
 * executor, so a slow SMTP server never holds a request (ADR-0005).
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
class AsyncConfig {}
