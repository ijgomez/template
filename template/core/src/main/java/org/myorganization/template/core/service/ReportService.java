package org.myorganization.template.core.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.myorganization.template.core.repository.ReportDefinitionRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.UserRepository;
import org.myorganization.template.domain.dto.FilterDef;
import org.myorganization.template.domain.dto.ReportColumnDTO;
import org.myorganization.template.domain.dto.ReportDTO;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.myorganization.template.domain.dto.ReportFilterDTO;
import org.myorganization.template.domain.dto.ReportResultDTO;
import org.myorganization.template.domain.entity.Report;
import org.myorganization.template.domain.entity.Profile;
import org.myorganization.template.domain.entity.User;
import org.myorganization.template.domain.enums.ExportFormat;
import org.myorganization.template.domain.enums.ReportColumnType;
import org.myorganization.template.domain.exception.AccessDeniedException;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ReportExportException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Service for managing report execution and export.
 * <p>
 * Provides methods to list user-assigned reports, retrieve filter definitions,
 * execute reports with server-side pagination, and export reports in multiple formats.
 * <p>
 * A report with a definition (filters, query and columns) is executed by the report engine.
 * A report without definition keeps the placeholder behavior (one row with id, name and
 * description) and is flagged as such in the result.
 * <p>
 * Every execution and export is logged by {@link ReportExecutionLog} (user, report, masked
 * parameters, duration, outcome), also when it fails.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReportService {

    private final ReportRepository reportRepository;
    private final Profile2ReportRepository profile2ReportRepository;
    private final UserRepository userRepository;
    private final ReportDefinitionRepository reportDefinitionRepository;
    private final ReportDefinitionValidator definitionValidator;
    private final ReportParameterConverter parameterConverter;
    private final ReportQueryExecutor queryExecutor;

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
     * Executes a report with server-side pagination and ordering.
     * <p>
     * Validates access, mandatory filters and filter value types, and runs the query of the
     * report definition. The sort of {@code pageable} may only use {@code sortable} columns of
     * the definition. A report without definition returns the placeholder row, flagged with
     * {@link ReportResultDTO#withoutDefinition()}.
     *
     * @param reportId the report identifier
     * @param userId   the user requesting execution
     * @param filters  the filter values provided by the user
     * @param pageable pagination and sort information
     * @return the page of rows with column metadata
     * @throws EntityNotFoundException if the report does not exist
     * @throws AccessDeniedException   if the user does not have the report assigned
     * @throws ValidationException     if a filter is missing or invalid, or the sort is not allowed
     */
    public ReportResultDTO execute(Long reportId, Long userId, Map<String, Object> filters, Pageable pageable) {
        long start = System.nanoTime();
        List<FilterDef> defs = List.of();
        Throwable error = null;
        try {
            Report report = reportRepository.findById(reportId)
                    .orElseThrow(() -> new EntityNotFoundException("Report", reportId));
            validateUserAccess(userId, reportId);
            Optional<ReportDefinitionDocument> definition = loadDefinition(reportId);
            if (definition.isEmpty()) {
                return placeholderResult(report, pageable);
            }
            defs = definition.get().filters();
            Map<String, Object> params = parameterConverter.convert(defs, filters);
            return queryExecutor.execute(definition.get(), params, pageable);
        } catch (RuntimeException e) {
            error = e;
            throw e;
        } finally {
            ReportExecutionLog.log("EXECUTE", userId, reportId, filters, defs, start, error);
        }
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
        long start = System.nanoTime();
        List<FilterDef> defs = List.of();
        Throwable error = null;
        try {
            Report report = reportRepository.findById(reportId)
                    .orElseThrow(() -> new EntityNotFoundException("Report", reportId));
            validateUserAccess(userId, reportId);
            Optional<ReportDefinitionDocument> definition = loadDefinition(reportId);
            if (definition.isPresent()) {
                defs = definition.get().filters();
                return switch (format) {
                    case CSV -> exportDefinedCsv(definition.get(), filters);
                    case TXT -> throw new ReportExportException("Export format TXT not supported for reports with a definition");
                    case PDF -> throw new ReportExportException("Export format PDF not yet implemented");
                    case XLSX -> throw new ReportExportException("Export format XLSX not yet implemented");
                };
            }
            return switch (format) {
                case CSV -> exportCsv(report);
                case TXT -> exportTxt(report);
                case PDF -> throw new ReportExportException("Export format PDF not yet implemented");
                case XLSX -> throw new ReportExportException("Export format XLSX not yet implemented");
            };
        } catch (RuntimeException e) {
            error = e;
            throw e;
        } finally {
            ReportExecutionLog.log("EXPORT", userId, reportId, filters, defs, start, error);
        }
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
     * Loads the filter definitions declared by a report: those of its definition, or an empty
     * list if it has none.
     *
     * @param reportId the report identifier
     * @return list of filter definitions for the report
     */
    private List<ReportFilterDTO> loadFilterDefinitions(Long reportId) {
        return loadDefinition(reportId)
                .map(ReportDefinitionDocument::filters)
                .map(filters -> filters.stream().map(this::toFilterDTO).toList())
                .orElseGet(List::of);
    }

    private ReportFilterDTO toFilterDTO(FilterDef def) {
        return new ReportFilterDTO(def.name(), def.type().name(), def.required(), def.label(),
                def.options(), def.defaultValue());
    }

    /** Reads and parses the stored definition of a report; empty if the report has none. */
    private Optional<ReportDefinitionDocument> loadDefinition(Long reportId) {
        return reportDefinitionRepository.findByReportId(reportId).map(entity -> {
            ReportDefinitionValidation validation = definitionValidator.validate(entity.getDefinition());
            if (!validation.isValid()) {
                log.error("Stored definition of report {} is not valid: {}", reportId, validation.errors());
                throw new IllegalStateException("The report definition is not valid");
            }
            return validation.document();
        });
    }

    private ReportResultDTO placeholderResult(Report report, Pageable pageable) {
        List<ReportColumnDTO> columns = List.of(
                new ReportColumnDTO("id", "id", ReportColumnType.NUMBER, false, false, null),
                new ReportColumnDTO("name", "name", ReportColumnType.STRING, false, false, null),
                new ReportColumnDTO("description", "description", ReportColumnType.STRING, false, false, null));
        List<Map<String, Object>> rows = generatePlaceholderData(report);
        int size = pageable != null && pageable.isPaged() ? pageable.getPageSize() : rows.size();
        int number = pageable != null && pageable.isPaged() ? pageable.getPageNumber() : 0;
        return new ReportResultDTO(columns, rows, rows.size(), 1, size, number, true);
    }

    private byte[] exportDefinedCsv(ReportDefinitionDocument definition, Map<String, Object> filters) {
        Map<String, Object> params = parameterConverter.convert(definition.filters(), filters);
        ReportResultDTO result = queryExecutor.executeForExport(definition, params, Sort.unsorted());
        StringBuilder sb = new StringBuilder();
        List<ReportColumnDTO> columns = result.columns();
        sb.append(String.join(",", columns.stream().map(c -> escapeCsv(c.label())).toList())).append("\r\n");
        for (Map<String, Object> row : result.rows()) {
            sb.append(String.join(",", columns.stream().map(c -> csvCell(row.get(c.field()))).toList()))
                    .append("\r\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Formats a cell; only text is protected against formulas so negative numbers stay numeric. */
    private String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        return escapeCsv(value.toString());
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
        if (value == null) {
            return "";
        }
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
