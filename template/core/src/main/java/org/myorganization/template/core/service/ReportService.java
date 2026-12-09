package org.myorganization.template.core.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.UserRepository;
import org.myorganization.template.domain.dto.ReportDTO;
import org.myorganization.template.domain.dto.ReportFilterDTO;
import org.myorganization.template.domain.entity.Report;
import org.myorganization.template.domain.entity.Profile;
import org.myorganization.template.domain.entity.User;
import org.myorganization.template.domain.enums.ExportFormat;
import org.myorganization.template.domain.exception.AccessDeniedException;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ReportExportException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Service for managing report execution and export.
 * <p>
 * Provides methods to list user-assigned reports, retrieve filter definitions,
 * execute reports with server-side pagination, and export reports in multiple formats.
 * <p>
 * This is a framework/template implementation. Real report execution logic is data-driven
 * and should be extended per project needs.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReportService {

    private final ReportRepository reportRepository;
    private final Profile2ReportRepository profile2ReportRepository;
    private final UserRepository userRepository;

    /**
     * Lists all reports visible to a given user, i.e. those assigned to the user's profile
     * via the profile2report table. Returns an empty list if the user has no profile.
     *
     * @param userId the user identifier
     * @return list of reports assigned to the user's profile
     */
    public List<ReportDTO> findByUser(Long userId) {
        Long profileId = resolveProfileId(userId);
        if (profileId == null) {
            return List.of();
        }
        return profile2ReportRepository.findByIdProfileId(profileId).stream()
                .map(a -> toDTO(a.getReport()))
                .toList();
    }

    private Long resolveProfileId(Long userId) {
        return userRepository.findById(userId)
                .map(User::getProfile)
                .map(Profile::getId)
                .orElse(null);
    }

    /**
     * Lists all available reports in the system.
     *
     * @return list of all reports
     */
    public List<ReportDTO> findAll() {
        return reportRepository.findAll().stream()
                .map(this::toDTO)
                .toList();
    }

    /**
     * Lists all reports with pagination and optional name filter.
     *
     * @param name     optional partial name filter (case-insensitive)
     * @param pageable pagination parameters
     * @return paginated results
     */
    public Page<ReportDTO> findAll(String name, Pageable pageable) {
        Page<Report> page;
        if (name != null && !name.isBlank()) {
            page = reportRepository.findByNameContainingIgnoreCase(name.trim(), pageable);
        } else {
            page = reportRepository.findAll(pageable);
        }
        return page.map(this::toDTO);
    }

    /**
     * Returns the filter definitions for a given report for the requesting user.
     * <p>
     * Validates that the report exists and that the user has it assigned before
     * exposing its filter definitions (SEC-08), so a user cannot enumerate the
     * filters of reports that were not granted to them.
     *
     * @param reportId the report identifier
     * @param userId   the user requesting the filter definitions
     * @return list of filter definitions for the report
     * @throws EntityNotFoundException if the report does not exist
     * @throws AccessDeniedException   if the user does not have the report assigned
     */
    public List<ReportFilterDTO> getFilters(Long reportId, Long userId) {
        if (!reportRepository.existsById(reportId)) {
            throw new EntityNotFoundException("Report", reportId);
        }
        validateUserAccess(userId, reportId);
        return loadFilterDefinitions(reportId);
    }

    /**
     * Executes a report with server-side pagination.
     * <p>
     * Validates that the user has the report assigned and that all mandatory filters are present.
     * Returns paginated results as a list of key-value maps.
     * <p>
     * This is a placeholder implementation that returns dummy data.
     *
     * @param reportId the report identifier
     * @param userId   the user requesting execution
     * @param filters  the filter values provided by the user
     * @param pageable pagination information
     * @return paginated report results
     * @throws EntityNotFoundException if the report does not exist
     * @throws AccessDeniedException   if the user does not have the report assigned
     * @throws ValidationException     if mandatory filters are missing
     */
    public Page<Map<String, Object>> execute(Long reportId, Long userId, Map<String, Object> filters, Pageable pageable) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new EntityNotFoundException("Report", reportId));

        validateUserAccess(userId, reportId);
        validateMandatoryFilters(reportId, filters);

        // Placeholder: return dummy paginated data
        List<Map<String, Object>> content = generatePlaceholderData(report);
        return new PageImpl<>(content, pageable, content.size());
    }

    /**
     * Exports a report in the specified format.
     * <p>
     * Validates that the user has the report assigned and that all mandatory filters are present.
     * Supports CSV and TXT formats. PDF and XLSX throw ReportExportException (not yet implemented).
     *
     * @param reportId the report identifier
     * @param userId   the user requesting export
     * @param filters  the filter values provided by the user
     * @param format   the export format (PDF, XLSX, CSV, TXT)
     * @return byte array of the exported file content
     * @throws EntityNotFoundException if the report does not exist
     * @throws AccessDeniedException   if the user does not have the report assigned
     * @throws ValidationException     if mandatory filters are missing
     * @throws ReportExportException   if the export format is not supported or export fails
     */
    public byte[] export(Long reportId, Long userId, Map<String, Object> filters, ExportFormat format) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new EntityNotFoundException("Report", reportId));

        validateUserAccess(userId, reportId);
        validateMandatoryFilters(reportId, filters);

        return switch (format) {
            case CSV -> exportCsv(report);
            case TXT -> exportTxt(report);
            case PDF -> throw new ReportExportException("Export format PDF not yet implemented");
            case XLSX -> throw new ReportExportException("Export format XLSX not yet implemented");
        };
    }

    /**
     * Validates that the report is assigned to the user's profile via profile2report.
     *
     * @param userId   the user identifier
     * @param reportId the report identifier
     * @throws AccessDeniedException if the user has no profile or the report is not assigned to it
     */
    void validateUserAccess(Long userId, Long reportId) {
        Long profileId = resolveProfileId(userId);
        if (profileId == null) {
            throw new AccessDeniedException("User does not have access to report with id: " + reportId);
        }
        boolean hasAccess = profile2ReportRepository.findByIdProfileId(profileId).stream()
                .anyMatch(ur -> ur.getReport().getId().equals(reportId));

        if (!hasAccess) {
            throw new AccessDeniedException("User does not have access to report with id: " + reportId);
        }
    }

    /**
     * Validates that all mandatory filters for a report are present in the provided filter map.
     *
     * @param reportId the report identifier
     * @param filters  the filter values provided by the user
     * @throws ValidationException if one or more mandatory filters are missing
     */
    void validateMandatoryFilters(Long reportId, Map<String, Object> filters) {
        List<ReportFilterDTO> filterDefs = loadFilterDefinitions(reportId);
        List<String> missingFilters = filterDefs.stream()
                .<String>mapMulti((def, consumer) -> {
                    if (def.required() && (filters == null || !filters.containsKey(def.name()) || filters.get(def.name()) == null)) {
                        consumer.accept(def.name());
                    }
                })
                .toList();

        if (!missingFilters.isEmpty()) {
            throw new ValidationException("Missing mandatory filters: " + String.join(", ", missingFilters));
        }
    }

    /**
     * Loads the filter definitions declared by a report.
     * <p>
     * Placeholder implementation returning an empty list; a real implementation
     * would query a report_filter table or external configuration. Used both by
     * {@link #getFilters(Long, Long)} (after access validation) and by
     * {@link #validateMandatoryFilters(Long, Map)} (internal execution check).
     *
     * @param reportId the report identifier
     * @return list of filter definitions for the report
     */
    private List<ReportFilterDTO> loadFilterDefinitions(Long reportId) {
        // Placeholder: real implementations would query report filter definitions
        return List.of();
    }

    private byte[] exportCsv(Report report) {
        StringBuilder sb = new StringBuilder();
        sb.append("id,name,description\n");
        sb.append(report.getId()).append(",")
                .append(escapeCsv(report.getName())).append(",")
                .append(escapeCsv(report.getDescription() != null ? report.getDescription() : ""))
                .append("\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] exportTxt(Report report) {
        StringBuilder sb = new StringBuilder();
        sb.append("Report: ").append(report.getName()).append("\n");
        sb.append("Description: ").append(report.getDescription() != null ? report.getDescription() : "N/A").append("\n");
        sb.append("---\n");
        sb.append("No data available (placeholder implementation)\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Escapes a CSV field. Values starting with a spreadsheet formula trigger
     * ({@code = + - @}, tab or carriage return) are prefixed with a single quote so
     * Excel/Sheets treat them as text instead of executing them (CSV injection).
     */
    private String escapeCsv(String value) {
        if (!value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0) {
            value = "'" + value;
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private List<Map<String, Object>> generatePlaceholderData(Report report) {
        List<Map<String, Object>> data = new ArrayList<>();
        Map<String, Object> row = new HashMap<>();
        row.put("id", report.getId());
        row.put("name", report.getName());
        row.put("description", report.getDescription());
        data.add(row);
        return data;
    }

    private ReportDTO toDTO(Report entity) {
        return new ReportDTO(
                entity.getId(),
                entity.getName(),
                entity.getDescription(),
                entity.getCategory() != null ? entity.getCategory().getId() : null,
                entity.getCategory() != null ? entity.getCategory().getName() : null,
                entity.getCreatedAt(),
                entity.getLastModifiedAt()
        );
    }
}
