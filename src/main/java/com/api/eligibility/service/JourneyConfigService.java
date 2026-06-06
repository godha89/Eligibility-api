package com.api.eligibility.service;

import com.api.eligibility.exception.JourneyNotFoundException;
import com.api.eligibility.model.rules.JourneyConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Loads and caches journey configuration files from {@code classpath:journeys/*.yml}.
 *
 * <p>On startup all YAML files under the journeys directory are parsed and indexed by
 * their {@code journey.name} field (upper-cased). At request time the lookup is O(1)
 * from the in-memory map; Spring's {@code @Cacheable} adds a second level of caching
 * for the (unlikely) case of a hot-reload scenario.
 *
 * <h2>Adding a new journey</h2>
 * <ol>
 *   <li>Create {@code src/main/resources/journeys/my-new-journey.yml}.</li>
 *   <li>Set {@code journey.name} to a unique upper-snake-case identifier,
 *       e.g. {@code MY_NEW_JOURNEY}.</li>
 *   <li>Restart the application — the new journey is picked up automatically.</li>
 * </ol>
 */
@Slf4j
@Service
public class JourneyConfigService {

    private static final String JOURNEY_RESOURCES_PATTERN = "classpath:journeys/*.yml";

    private final ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());
    private final Map<String, JourneyConfig> journeyRegistry = new HashMap<>();

    @PostConstruct
    void loadAllJourneys() throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources(JOURNEY_RESOURCES_PATTERN);

        if (resources.length == 0) {
            log.warn("No journey YAML files found under classpath:journeys/");
            return;
        }

        for (Resource resource : resources) {
            try {
                JourneyConfig config = yamlMapper.readValue(
                        resource.getInputStream(), JourneyConfig.class);

                String journeyName = config.getJourney().getName().toUpperCase();
                journeyRegistry.put(journeyName, config);

                log.info("Loaded journey config: name={} version={} phases={} file={}",
                        journeyName,
                        config.getJourney().getVersion(),
                        config.getJourney().getPhases().size(),
                        resource.getFilename());

            } catch (IOException e) {
                log.error("Failed to parse journey config file '{}': {}",
                        resource.getFilename(), e.getMessage(), e);
                throw e;
            }
        }

        log.info("Journey config loading complete. Registered journeys: {}", journeyRegistry.keySet());
    }

    /**
     * Returns the journey configuration for the given journey name.
     *
     * @param journeyName case-insensitive journey identifier, e.g. {@code personal_loan}
     * @return the parsed journey configuration
     * @throws JourneyNotFoundException if no YAML file is registered for this name
     */
    @Cacheable(value = "journeyConfigs", key = "#journeyName.toUpperCase()")
    public JourneyConfig getJourneyConfig(String journeyName) {
        String key = journeyName.toUpperCase();
        JourneyConfig config = journeyRegistry.get(key);
        if (config == null) {
            throw new JourneyNotFoundException(
                    "No journey configuration found for journey '%s'. Available journeys: %s"
                            .formatted(journeyName, journeyRegistry.keySet()));
        }
        return config;
    }

    /** Returns the set of all registered journey names. */
    public Set<String> getRegisteredJourneyNames() {
        return Set.copyOf(journeyRegistry.keySet());
    }
}
