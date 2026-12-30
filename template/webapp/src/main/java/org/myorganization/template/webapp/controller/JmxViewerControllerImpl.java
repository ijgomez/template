package org.myorganization.template.webapp.controller;

import java.util.List;

import org.myorganization.template.core.service.jmx.JmxViewerService;
import org.myorganization.template.domain.dto.JmxDomainDTO;
import org.myorganization.template.domain.dto.JmxMBeanDetailDTO;
import org.myorganization.template.domain.dto.JmxMBeanSummaryDTO;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation of {@link JmxViewerController}. Delegates to {@link JmxViewerService}.
 */
@RestController
@RequiredArgsConstructor
public class JmxViewerControllerImpl implements JmxViewerController {

    private final JmxViewerService jmxViewerService;

    @Override
    public ResponseEntity<List<JmxDomainDTO>> findDomains() {
        return ResponseEntity.ok(jmxViewerService.listDomains(getAuthenticatedUsername()));
    }

    @Override
    public ResponseEntity<List<JmxMBeanSummaryDTO>> findMBeans(String domain, String search) {
        return ResponseEntity.ok(jmxViewerService.listMBeans(domain, search, getAuthenticatedUsername()));
    }

    @Override
    public ResponseEntity<JmxMBeanDetailDTO> findMBean(String name) {
        return ResponseEntity.ok(jmxViewerService.getMBean(name, getAuthenticatedUsername()));
    }

    private String getAuthenticatedUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw new AuthenticationCredentialsNotFoundException("No authenticated user in security context");
        }
        return authentication.getName();
    }
}
