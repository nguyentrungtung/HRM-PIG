package vn.hrmpig.document.internal.service;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Spring configuration for the document module (properties + daily expiry scan scheduler). */
@Configuration
@EnableConfigurationProperties(DocumentProperties.class)
@EnableScheduling
class DocumentConfiguration {}
