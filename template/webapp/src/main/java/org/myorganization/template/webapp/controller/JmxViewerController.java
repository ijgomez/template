package org.myorganization.template.webapp.controller;

import java.util.List;

import org.myorganization.template.domain.dto.JmxDomainDTO;
import org.myorganization.template.domain.dto.JmxMBeanDetailDTO;
import org.myorganization.template.domain.dto.JmxMBeanSummaryDTO;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * REST controller for the read-only JMX viewer of the administration area.
 * <p>
 * Access requires the {@code JMX_VIEWER_READ} authority. Only GET operations are exposed. The
 * {@code ObjectName} travels as a query parameter because it contains characters that are not safe in a path.
 */
@Validated
@RequestMapping("/api/v1/administration/jmx")
public interface JmxViewerController {

    /**
     * Lists the JMX domains of the local JVM, ordered by name.
     *
     * @return 200 OK with the domains and their MBean count
     */
    @GetMapping("/domains")
    ResponseEntity<List<JmxDomainDTO>> findDomains();

    /**
     * Lists the registered MBeans, optionally filtered by domain and by a case-insensitive text.
     *
     * @param domain optional domain name
     * @param search optional text (max. 200 characters)
     * @return 200 OK with the MBeans ordered by object name
     */
    @GetMapping("/mbeans")
    ResponseEntity<List<JmxMBeanSummaryDTO>> findMBeans(
            @RequestParam(required = false) String domain,
            @RequestParam(required = false) @Size(max = 200) String search);

    /**
     * Returns the detail of a single MBean.
     *
     * @param name the exact {@code ObjectName}
     * @return 200 OK with attributes and operations; 400 if invalid or a pattern; 404 if not registered
     */
    @GetMapping("/mbean")
    ResponseEntity<JmxMBeanDetailDTO> findMBean(@RequestParam @NotBlank String name);
}
