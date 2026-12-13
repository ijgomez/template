package org.myorganization.template.core.service;

import org.myorganization.template.core.repository.InterfaceRepository;
import org.myorganization.template.domain.entity.Interface;
import org.myorganization.template.domain.enums.InterfaceStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Registers interfaces exposed by the application itself (e.g. SOAP/REST web services)
 * in the {@code interface} table. Registration is idempotent by interface name.
 */
@Service
@RequiredArgsConstructor
public class InterfaceRegistrationService {

    /** Check frequency (seconds) assigned to newly registered interfaces; the column is not nullable. */
    static final int DEFAULT_CHECK_FREQUENCY = 60;

    private final InterfaceRepository interfaceRepository;

    /**
     * Registers the interface if no interface with the same name exists; otherwise
     * refreshes its description, url and protocol and marks it as {@link InterfaceStatus#ACTIVE}.
     *
     * @param name        the unique interface name
     * @param description the interface description (nullable)
     * @param url         the interface url (nullable)
     * @param protocol    the interface protocol (e.g. SOAP, REST)
     */
    @Transactional
    public void register(String name, String description, String url, String protocol) {
        Interface entity = interfaceRepository.findFirstByName(name).orElseGet(Interface::new);
        entity.setName(name);
        entity.setDescription(description);
        entity.setUrl(url);
        entity.setProtocol(protocol);
        entity.setStatus(InterfaceStatus.ACTIVE);
        if (entity.getCheckFrequency() == null) {
            entity.setCheckFrequency(DEFAULT_CHECK_FREQUENCY);
        }
        interfaceRepository.save(entity);
    }
}
