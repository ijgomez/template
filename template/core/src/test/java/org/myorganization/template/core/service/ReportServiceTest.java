package org.myorganization.template.core.service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.UserRepository;
import org.myorganization.template.domain.dto.ReportDTO;
import org.myorganization.template.domain.entity.Report;
import org.myorganization.template.domain.entity.Profile;
import org.myorganization.template.domain.entity.Profile2Report;
import org.myorganization.template.domain.entity.User;
import org.myorganization.template.domain.enums.ExportFormat;
import org.myorganization.template.domain.exception.AccessDeniedException;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ReportExportException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private Profile2ReportRepository profile2ReportRepository;

    @Mock
    private UserRepository userRepository;

    private static final Long PROFILE_ID = 5L;

    private ReportService reportService;

    @BeforeEach
    void setUp() {
        reportService = new ReportService(reportRepository, profile2ReportRepository, userRepository,
                org.mockito.Mockito.mock(org.myorganization.template.core.repository.ReportDefinitionRepository.class),
                org.mockito.Mockito.mock(ReportDefinitionValidator.class),
                org.mockito.Mockito.mock(ReportParameterConverter.class),
                org.mockito.Mockito.mock(ReportQueryExecutor.class),
                new org.myorganization.template.core.config.ReportProperties());
    }

    @Test
    @DisplayName("findByUser: returns reports assigned to user")
    void findByUser_returnsAssignedReports() {
        Long userId = 1L;
        Report report1 = createReport(10L, "Sales Report", "Monthly sales");
        Report report2 = createReport(20L, "HR Report", "Employee data");

        Profile2Report ur1 = givenUserWithProfile(userId, report1);
        Profile2Report ur2 = new Profile2Report(ur1.getProfile(), report2);

        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(List.of(ur1, ur2));

        List<ReportDTO> result = reportService.findByUser(userId);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).id()).isEqualTo(10L);
        assertThat(result.get(0).name()).isEqualTo("Sales Report");
        assertThat(result.get(1).id()).isEqualTo(20L);
        assertThat(result.get(1).name()).isEqualTo("HR Report");
    }

    @Test
    @DisplayName("findByUser: returns empty list when user has no reports")
    void findByUser_noReports_returnsEmptyList() {
        Long userId = 1L;
        givenUserWithProfile(userId);
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(Collections.emptyList());

        List<ReportDTO> result = reportService.findByUser(userId);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("getFilters: report assigned to the user returns filter definitions (empty placeholder)")
    void getFilters_assignedReport_returnsFilters() {
        Long reportId = 10L;
        Long userId = 1L;
        Report report = createReport(reportId, "Sales Report", "Monthly sales");
        Profile2Report ur = givenUserWithProfile(userId, report);

        when(reportRepository.existsById(reportId)).thenReturn(true);
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(List.of(ur));

        var filters = reportService.getFilters(reportId, userId);

        assertThat(filters).isEmpty();
    }

    @Test
    @DisplayName("getFilters: report not assigned to the user throws AccessDeniedException")
    void getFilters_unassignedReport_throwsAccessDeniedException() {
        Long reportId = 10L;
        Long userId = 1L;

        when(reportRepository.existsById(reportId)).thenReturn(true);
        givenUserWithProfile(userId);
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(Collections.emptyList());

        assertThatThrownBy(() -> reportService.getFilters(reportId, userId))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("does not have access")
                .hasMessageContaining("10");
    }

    @Test
    @DisplayName("getFilters: non-existing report throws EntityNotFoundException")
    void getFilters_nonExistingReport_throwsEntityNotFoundException() {
        Long reportId = 999L;
        Long userId = 1L;
        when(reportRepository.existsById(reportId)).thenReturn(false);

        assertThatThrownBy(() -> reportService.getFilters(reportId, userId))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Report")
                .hasMessageContaining("999");
    }

    @Test
    @DisplayName("execute: authorized user can execute report")
    void execute_authorizedUser_returnsResults() {
        Long reportId = 10L;
        Long userId = 1L;
        Report report = createReport(reportId, "Sales Report", "Monthly sales");
        Profile2Report ur = givenUserWithProfile(userId, report);

        when(reportRepository.findById(reportId)).thenReturn(Optional.of(report));
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(List.of(ur));

        Pageable pageable = PageRequest.of(0, 10);
        Map<String, Object> filters = new HashMap<>();

        var result = reportService.execute(reportId, userId, filters, pageable);

        assertThat(result).isNotNull();
        assertThat(result.rows()).isNotEmpty();
        assertThat(result.withoutDefinition()).isTrue();
    }

    @Test
    @DisplayName("execute: unauthorized user throws AccessDeniedException")
    void execute_unauthorizedUser_throwsAccessDeniedException() {
        Long reportId = 10L;
        Long userId = 1L;
        Report report = createReport(reportId, "Sales Report", "Monthly sales");

        when(reportRepository.findById(reportId)).thenReturn(Optional.of(report));
        givenUserWithProfile(userId);
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(Collections.emptyList());

        Pageable pageable = PageRequest.of(0, 10);
        Map<String, Object> filters = new HashMap<>();

        assertThatThrownBy(() -> reportService.execute(reportId, userId, filters, pageable))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("does not have access");
    }

    @Test
    @DisplayName("execute: non-existing report throws EntityNotFoundException")
    void execute_nonExistingReport_throwsEntityNotFoundException() {
        Long reportId = 999L;
        Long userId = 1L;

        when(reportRepository.findById(reportId)).thenReturn(Optional.empty());

        Pageable pageable = PageRequest.of(0, 10);
        Map<String, Object> filters = new HashMap<>();

        assertThatThrownBy(() -> reportService.execute(reportId, userId, filters, pageable))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Report")
                .hasMessageContaining("999");
    }

    @Test
    @DisplayName("export CSV: authorized user gets byte array")
    void export_csv_authorizedUser_returnsByteArray() {
        Long reportId = 10L;
        Long userId = 1L;
        Report report = createReport(reportId, "Sales Report", "Monthly sales");
        Profile2Report ur = givenUserWithProfile(userId, report);

        when(reportRepository.findById(reportId)).thenReturn(Optional.of(report));
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(List.of(ur));

        Map<String, Object> filters = new HashMap<>();

        byte[] result = reportService.export(reportId, userId, filters, ExportFormat.CSV);

        assertThat(result).isNotNull();
        String csv = new String(result);
        assertThat(csv).contains("id,name,description").contains("Sales Report");
    }

    @Test
    @DisplayName("export TXT: authorized user gets byte array")
    void export_txt_authorizedUser_returnsByteArray() {
        Long reportId = 10L;
        Long userId = 1L;
        Report report = createReport(reportId, "Sales Report", "Monthly sales");
        Profile2Report ur = givenUserWithProfile(userId, report);

        when(reportRepository.findById(reportId)).thenReturn(Optional.of(report));
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(List.of(ur));

        Map<String, Object> filters = new HashMap<>();

        byte[] result = reportService.export(reportId, userId, filters, ExportFormat.TXT);

        assertThat(result).isNotNull();
        String txt = new String(result);
        assertThat(txt).contains("Report: Sales Report").contains("Description: Monthly sales");
    }

    @Test
    @DisplayName("export PDF: throws ReportExportException (not yet implemented)")
    void export_pdf_throwsReportExportException() {
        Long reportId = 10L;
        Long userId = 1L;
        Report report = createReport(reportId, "Sales Report", "Monthly sales");
        Profile2Report ur = givenUserWithProfile(userId, report);

        when(reportRepository.findById(reportId)).thenReturn(Optional.of(report));
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(List.of(ur));

        Map<String, Object> filters = new HashMap<>();

        assertThatThrownBy(() -> reportService.export(reportId, userId, filters, ExportFormat.PDF))
                .isInstanceOf(ReportExportException.class)
                .hasMessageContaining("not yet implemented");
    }

    @Test
    @DisplayName("export XLSX: throws ReportExportException (not yet implemented)")
    void export_xlsx_throwsReportExportException() {
        Long reportId = 10L;
        Long userId = 1L;
        Report report = createReport(reportId, "Sales Report", "Monthly sales");
        Profile2Report ur = givenUserWithProfile(userId, report);

        when(reportRepository.findById(reportId)).thenReturn(Optional.of(report));
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(List.of(ur));

        Map<String, Object> filters = new HashMap<>();

        assertThatThrownBy(() -> reportService.export(reportId, userId, filters, ExportFormat.XLSX))
                .isInstanceOf(ReportExportException.class)
                .hasMessageContaining("not yet implemented");
    }

    @Test
    @DisplayName("export: unauthorized user throws AccessDeniedException")
    void export_unauthorizedUser_throwsAccessDeniedException() {
        Long reportId = 10L;
        Long userId = 1L;
        Report report = createReport(reportId, "Sales Report", "Monthly sales");

        when(reportRepository.findById(reportId)).thenReturn(Optional.of(report));
        givenUserWithProfile(userId);
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(Collections.emptyList());

        Map<String, Object> filters = new HashMap<>();

        assertThatThrownBy(() -> reportService.export(reportId, userId, filters, ExportFormat.CSV))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("does not have access");
    }

    @Test
    @DisplayName("validateUserAccess: user with report access does not throw")
    void validateUserAccess_userHasAccess_doesNotThrow() {
        Long userId = 1L;
        Long reportId = 10L;
        Report report = createReport(reportId, "Test", null);
        Profile2Report ur = givenUserWithProfile(userId, report);

        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(List.of(ur));

        // Should not throw
        reportService.validateUserAccess(userId, reportId);
    }

    @Test
    @DisplayName("validateUserAccess: user without report access throws AccessDeniedException")
    void validateUserAccess_userLacksAccess_throwsAccessDeniedException() {
        Long userId = 1L;
        Long reportId = 10L;

        givenUserWithProfile(userId);
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(Collections.emptyList());

        assertThatThrownBy(() -> reportService.validateUserAccess(userId, reportId))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("does not have access")
                .hasMessageContaining("10");
    }

    @Test
    @DisplayName("findAll: returns all reports as DTOs")
    void findAll_returnsAllReports() {
        Report report1 = createReport(10L, "Sales", "Monthly");
        Report report2 = createReport(20L, "HR", "Employees");

        when(reportRepository.findAll()).thenReturn(List.of(report1, report2));

        List<ReportDTO> result = reportService.findAll();

        assertThat(result).hasSize(2);
        assertThat(result.get(0).name()).isEqualTo("Sales");
        assertThat(result.get(1).name()).isEqualTo("HR");
    }

    @Test
    @DisplayName("findAll(name, pageable): with name filter uses name-containing query")
    void findAll_withNameFilter_usesFilteredQuery() {
        Report report = createReport(10L, "Sales", "Monthly");
        Pageable pageable = PageRequest.of(0, 10);
        Page<Report> page = new org.springframework.data.domain.PageImpl<>(List.of(report), pageable, 1);

        when(reportRepository.findByNameContainingIgnoreCase("sales", pageable)).thenReturn(page);

        Page<ReportDTO> result = reportService.findAll("  sales  ", pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).name()).isEqualTo("Sales");
    }

    @Test
    @DisplayName("findAll(name, pageable): with blank name uses unfiltered query")
    void findAll_withBlankName_usesUnfilteredQuery() {
        Report report = createReport(10L, "Sales", "Monthly");
        Pageable pageable = PageRequest.of(0, 10);
        Page<Report> page = new org.springframework.data.domain.PageImpl<>(List.of(report), pageable, 1);

        when(reportRepository.findAll(pageable)).thenReturn(page);

        Page<ReportDTO> result = reportService.findAll("   ", pageable);

        assertThat(result.getContent()).hasSize(1);
    }

    @Test
    @DisplayName("findAll(name, pageable): with null name uses unfiltered query")
    void findAll_withNullName_usesUnfilteredQuery() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Report> page = new org.springframework.data.domain.PageImpl<>(Collections.emptyList(), pageable, 0);

        when(reportRepository.findAll(pageable)).thenReturn(page);

        Page<ReportDTO> result = reportService.findAll(null, pageable);

        assertThat(result.getContent()).isEmpty();
    }

    @Test
    @DisplayName("export CSV: values containing comma and quotes are escaped")
    void export_csv_escapesSpecialCharacters() {
        Long reportId = 10L;
        Long userId = 1L;
        Report report = createReport(reportId, "Sales, Q1 \"final\"", "Line1\nLine2");
        Profile2Report ur = givenUserWithProfile(userId, report);

        when(reportRepository.findById(reportId)).thenReturn(Optional.of(report));
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(List.of(ur));

        byte[] result = reportService.export(reportId, userId, new HashMap<>(), ExportFormat.CSV);

        String csv = new String(result);
        // The name has a comma and quotes, so it must be wrapped in quotes with doubled quotes.
        assertThat(csv).contains("\"Sales, Q1 \"\"final\"\"\"");
    }

    @Test
    @DisplayName("export CSV: values starting with a formula character are neutralized (SEC-15)")
    void export_csv_neutralizesFormulaInjection() {
        Long reportId = 10L;
        Long userId = 1L;
        Report report = createReport(reportId, "=cmd|' /C calc'!A0", "@SUM(1+1)");
        Profile2Report ur = givenUserWithProfile(userId, report);
        when(reportRepository.findById(reportId)).thenReturn(Optional.of(report));
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(List.of(ur));

        String csv = new String(reportService.export(reportId, userId, new HashMap<>(), ExportFormat.CSV));

        assertThat(csv).contains(",'=cmd|' /C calc'!A0,'@SUM(1+1)");
        assertThat(csv).doesNotContain(",=cmd").doesNotContain(",@SUM");
    }

    @Test
    @DisplayName("export TXT: null description renders N/A")
    void export_txt_nullDescription_rendersNA() {
        Long reportId = 10L;
        Long userId = 1L;
        Report report = createReport(reportId, "Sales", null);
        Profile2Report ur = givenUserWithProfile(userId, report);

        when(reportRepository.findById(reportId)).thenReturn(Optional.of(report));
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(List.of(ur));

        byte[] result = reportService.export(reportId, userId, new HashMap<>(), ExportFormat.TXT);

        assertThat(new String(result)).contains("Description: N/A");
    }

    @Test
    @DisplayName("findByUser: user without profile returns empty list without querying associations")
    void findByUser_userWithoutProfile_returnsEmptyList() {
        Long userId = 1L;
        User user = new User();
        user.setId(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        List<ReportDTO> result = reportService.findByUser(userId);

        assertThat(result).isEmpty();
        verifyNoInteractions(profile2ReportRepository);
    }

    @Test
    @DisplayName("validateUserAccess: user without profile throws AccessDeniedException")
    void validateUserAccess_userWithoutProfile_throwsAccessDeniedException() {
        Long userId = 1L;
        User user = new User();
        user.setId(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> reportService.validateUserAccess(userId, 10L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("does not have access");
        verifyNoInteractions(profile2ReportRepository);
    }

    private Profile2Report givenUserWithProfile(Long userId, Report report) {
        Profile profile = givenUserWithProfile(userId);
        return new Profile2Report(profile, report);
    }

    private Profile givenUserWithProfile(Long userId) {
        Profile profile = new Profile();
        profile.setId(PROFILE_ID);
        User user = new User();
        user.setId(userId);
        user.setProfile(profile);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        return profile;
    }

    private Report createReport(Long id, String name, String description) {
        Report report = new Report();
        report.setId(id);
        report.setName(name);
        report.setDescription(description);
        report.setCreatedAt(OffsetDateTime.now(ZoneOffset.UTC));
        report.setLastModifiedAt(OffsetDateTime.now(ZoneOffset.UTC));
        return report;
    }
}
