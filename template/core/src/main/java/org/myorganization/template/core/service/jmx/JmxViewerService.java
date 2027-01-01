package org.myorganization.template.core.service.jmx;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

import javax.management.InstanceNotFoundException;
import javax.management.IntrospectionException;
import javax.management.MBeanAttributeInfo;
import javax.management.MBeanInfo;
import javax.management.MBeanOperationInfo;
import javax.management.MBeanParameterInfo;
import javax.management.MBeanServer;
import javax.management.MalformedObjectNameException;
import javax.management.ObjectName;
import javax.management.ReflectionException;

import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.core.service.jmx.JmxValueConverter.ConvertedValue;
import org.myorganization.template.domain.dto.AuditLogEntry;
import org.myorganization.template.domain.dto.JmxAttributeDTO;
import org.myorganization.template.domain.dto.JmxDomainDTO;
import org.myorganization.template.domain.dto.JmxMBeanDetailDTO;
import org.myorganization.template.domain.dto.JmxMBeanSummaryDTO;
import org.myorganization.template.domain.dto.JmxOperationDTO;
import org.myorganization.template.domain.dto.JmxParameterDTO;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/**
 * Read-only browser of the MBeans of the local JVM.
 *
 * <p>Only {@code getDomains}, {@code queryNames}, {@code isRegistered}, {@code getMBeanInfo} and
 * {@code getAttribute} are used: never {@code setAttribute} nor {@code invoke}. Audit is written
 * directly with {@link AuditService#log} (not {@code @Auditable}) so failures are recorded too.
 * Attribute values are never written to the audit.
 */
@Slf4j
@Service
public class JmxViewerService {

    static final String ENTITY_NAME = "JmxViewer";
    static final int MAX_SEARCH_AUDIT_LENGTH = 200;
    private static final String INVALID_NAME_MESSAGE = "The MBean name is not a valid ObjectName";
    private static final String NOT_FOUND_MESSAGE = "MBean not found";

    private final MBeanServer mBeanServer;
    private final JmxValueConverter converter;
    private final AuditService auditService;

    public JmxViewerService(MBeanServer mBeanServer, JmxValueConverter converter, AuditService auditService) {
        this.mBeanServer = mBeanServer;
        this.converter = converter;
        this.auditService = auditService;
    }

    /**
     * Lists the domains with their MBean count, ordered by name.
     *
     * @param username the authenticated user
     * @return domains
     */
    public List<JmxDomainDTO> listDomains(String username) {
        TreeMap<String, Integer> counts = new TreeMap<>();
        for (String domain : mBeanServer.getDomains()) {
            counts.put(domain, 0);
        }
        for (ObjectName name : mBeanServer.queryNames(null, null)) {
            counts.merge(name.getDomain(), 1, Integer::sum);
        }
        List<JmxDomainDTO> result = new ArrayList<>(counts.size());
        counts.forEach((name, count) -> result.add(new JmxDomainDTO(name, count)));
        audit(username, "audit.jmx.listDomains");
        return result;
    }

    /**
     * Lists MBeans ordered by object name, optionally filtered.
     *
     * @param domain exact domain name, or null/blank for all
     * @param search case-insensitive substring of the object name, or null/blank for none
     * @param username the authenticated user
     * @return summaries
     */
    public List<JmxMBeanSummaryDTO> listMBeans(String domain, String search, String username) {
        boolean byDomain = domain != null && !domain.isBlank();
        String needle = search == null || search.isBlank() ? null : search.toLowerCase(Locale.ROOT);
        List<JmxMBeanSummaryDTO> result = new ArrayList<>();
        for (ObjectName name : mBeanServer.queryNames(null, null)) {
            String text = name.toString();
            boolean domainMatches = !byDomain || name.getDomain().equals(domain);
            boolean needleMatches = needle == null || text.toLowerCase(Locale.ROOT).contains(needle);
            if (domainMatches && needleMatches) {
                result.add(new JmxMBeanSummaryDTO(text, name.getDomain()));
            }
        }
        result.sort(Comparator.comparing(JmxMBeanSummaryDTO::objectName));
        String shownSearch = search == null ? "" : search.substring(0, Math.min(search.length(), MAX_SEARCH_AUDIT_LENGTH));
        audit(username, "audit.jmx.listMBeans", domain, shownSearch);
        return result;
    }

    /**
     * Returns the detail of one MBean.
     *
     * @param name exact object name (no wildcards)
     * @param username the authenticated user
     * @return the detail
     * @throws ValidationException if the name is malformed or a pattern
     * @throws EntityNotFoundException if the MBean is not registered
     */
    public JmxMBeanDetailDTO getMBean(String name, String username) {
        ObjectName objectName;
        try {
            objectName = new ObjectName(name);
        } catch (MalformedObjectNameException | NullPointerException e) {
            auditGet(username, "INVALID", name);
            throw new ValidationException(INVALID_NAME_MESSAGE);
        }
        if (objectName.isPattern()) {
            auditGet(username, "INVALID", name);
            throw new ValidationException(INVALID_NAME_MESSAGE);
        }
        if (!mBeanServer.isRegistered(objectName)) {
            auditGet(username, "NOT_FOUND", name);
            throw new EntityNotFoundException(NOT_FOUND_MESSAGE);
        }
        try {
            JmxMBeanDetailDTO detail = readDetail(objectName);
            auditGet(username, "SUCCESS", objectName.toString());
            return detail;
        } catch (InstanceNotFoundException e) {
            auditGet(username, "NOT_FOUND", objectName.toString());
            throw new EntityNotFoundException(NOT_FOUND_MESSAGE);
        } catch (IntrospectionException | ReflectionException e) {
            auditGet(username, "FAILED", objectName.toString());
            throw new IllegalStateException("The MBean metadata could not be read");
        }
    }

    private JmxMBeanDetailDTO readDetail(ObjectName objectName)
            throws InstanceNotFoundException, IntrospectionException, ReflectionException {
        MBeanInfo info = mBeanServer.getMBeanInfo(objectName);
        List<JmxAttributeDTO> attributes = new ArrayList<>();
        MBeanAttributeInfo[] attributeInfos = info.getAttributes();
        for (MBeanAttributeInfo attr : attributeInfos == null ? new MBeanAttributeInfo[0] : attributeInfos) {
            attributes.add(readAttribute(objectName, attr));
        }
        attributes.sort(Comparator.comparing(JmxAttributeDTO::name));
        List<JmxOperationDTO> operations = new ArrayList<>();
        MBeanOperationInfo[] operationInfos = info.getOperations();
        for (MBeanOperationInfo op : operationInfos == null ? new MBeanOperationInfo[0] : operationInfos) {
            List<JmxParameterDTO> params = new ArrayList<>();
            for (MBeanParameterInfo p : op.getSignature()) {
                params.add(new JmxParameterDTO(p.getName(), p.getType()));
            }
            operations.add(new JmxOperationDTO(op.getName(), op.getReturnType(), op.getDescription(), params));
        }
        operations.sort(Comparator.comparing(JmxOperationDTO::name));
        return new JmxMBeanDetailDTO(objectName.toString(), info.getClassName(), info.getDescription(),
                attributes, operations);
    }

    private JmxAttributeDTO readAttribute(ObjectName objectName, MBeanAttributeInfo attr)
            throws InstanceNotFoundException {
        if (!attr.isReadable()) {
            return new JmxAttributeDTO(attr.getName(), attr.getType(), false, attr.isWritable(),
                    null, false, false, null);
        }
        try {
            Object raw = mBeanServer.getAttribute(objectName, attr.getName());
            ConvertedValue converted = converter.convert(attr.getName(), raw);
            return new JmxAttributeDTO(attr.getName(), attr.getType(), true, attr.isWritable(),
                    converted.json(), converted.masked(), converted.truncated(), null);
        } catch (InstanceNotFoundException e) {
            throw e;
        } catch (Exception | LinkageError e) {
            return new JmxAttributeDTO(attr.getName(), attr.getType(), true, attr.isWritable(),
                    null, false, false, e.getClass().getSimpleName());
        }
    }

    private void auditGet(String username, String outcome, String objectName) {
        audit(username, "audit.jmx.getMBean", outcome, objectName);
    }

    private void audit(String username, String messageKey, Object... messageArgs) {
        try {
            auditService.log(AuditLogEntry.ofMessage(username, OperationType.EXECUTE, AuditSection.SYSTEM,
                    null, ENTITY_NAME, messageKey, messageArgs));
        } catch (RuntimeException e) {
            log.error("Could not write JMX viewer audit entry", e);
        }
    }
}
