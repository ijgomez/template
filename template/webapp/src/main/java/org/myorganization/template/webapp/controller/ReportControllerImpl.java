package org.myorganization.template.webapp.controller;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.ReportService;
import org.myorganization.template.core.service.UserService;
import org.myorganization.template.domain.dto.ReportDTO;
import org.myorganization.template.domain.dto.ReportFilterDTO;
import org.myorganization.template.domain.dto.ReportResultDTO;
import org.myorganization.template.domain.dto.UserDTO;
import org.myorganization.template.domain.entity.BaseEntity_;
import org.myorganization.template.domain.entity.Report_;
import org.myorganization.template.domain.enums.ExportFormat;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation of {@link ReportController}.
 */
@RestController
@RequiredArgsConstructor
public class ReportControllerImpl implements ReportController {

    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of(BaseEntity_.ID, Report_.NAME, Report_.DESCRIPTION, BaseEntity_.CREATED_AT, BaseEntity_.LAST_MODIFIED_AT);

    private final ReportService reportService;
    private final UserService userService;

    @Override
    public ResponseEntity<List<ReportDTO>> findByUser() {
        Long userId = getAuthenticatedUserId();
        List<ReportDTO> reports = reportService.findByUser(userId);
        return ResponseEntity.ok(reports);
    }

    @Override
    public ResponseEntity<List<ReportDTO>> findAll() {
        List<ReportDTO> reports = reportService.findAll();
        return ResponseEntity.ok(reports);
    }

    @Override
    public ResponseEntity<Page<ReportDTO>> search(
            String name,
            Pageable pageable) {
        Page<ReportDTO> page = reportService.findAll(name,
                SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        return ResponseEntity.ok(page);
    }

    @Override
    public ResponseEntity<List<ReportFilterDTO>> getFilters(Long id) {
        Long userId = getAuthenticatedUserId();
        List<ReportFilterDTO> filters = reportService.getFilters(id, userId);
        return ResponseEntity.ok(filters);
    }

    @Override
    public ResponseEntity<ReportResultDTO> execute(
            Long id,
            Map<String, Object> filters,
            Pageable pageable) {

        Long userId = getAuthenticatedUserId();
        Map<String, Object> safeFilters = filters != null ? filters : Map.of();
        ReportResultDTO result = reportService.execute(id, userId, safeFilters, pageable);
        return ResponseEntity.ok(result);
    }

    @Override
    public ResponseEntity<byte[]> export(
            Long id,
            ExportFormat format,
            Map<String, Object> filters) {

        Long userId = getAuthenticatedUserId();
        Map<String, Object> safeFilters = filters != null ? filters : Map.of();
        byte[] content = reportService.export(id, userId, safeFilters, format);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(getMediaType(format));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("report_" + id + "." + format.name().toLowerCase())
                .build());

        return ResponseEntity.ok()
                .headers(headers)
                .body(content);
    }

    /**
     * Resolves the appropriate Content-Type for the given export format.
     *
     * @param format the export format
     * @return the corresponding MediaType
     */
    private MediaType getMediaType(ExportFormat format) {
        return switch (format) {
            case PDF -> MediaType.APPLICATION_PDF;
            case XLSX -> MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            case CSV -> MediaType.parseMediaType("text/csv;charset=UTF-8");
            case TXT -> MediaType.TEXT_PLAIN;
        };
    }

    /**
     * Extracts the authenticated user's ID from the Spring Security context.
     *
     * @return the authenticated user's identifier
     */
    private Long getAuthenticatedUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw new AuthenticationCredentialsNotFoundException("No authenticated user in security context");
        }
        String username = authentication.getName();
        UserDTO user = userService.findByUsername(username);
        return user.id();
    }

}
