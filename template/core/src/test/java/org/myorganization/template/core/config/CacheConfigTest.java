package org.myorganization.template.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.repository.ParameterRepository;
import org.myorganization.template.core.repository.ReportDefinitionRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.core.service.ParameterService;
import org.myorganization.template.core.service.ReportDefinitionLoader;
import org.myorganization.template.core.service.ReportDefinitionService;
import org.myorganization.template.core.service.ReportDefinitionValidation;
import org.myorganization.template.core.service.ReportDefinitionValidator;
import org.myorganization.template.core.service.ReportParameterConverter;
import org.myorganization.template.core.service.ReportQueryExecutor;
import org.myorganization.template.domain.dto.ParameterDTO;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.myorganization.template.domain.entity.Parameter;
import org.myorganization.template.domain.entity.Report;
import org.myorganization.template.domain.entity.ReportDefinition;
import org.myorganization.template.domain.enums.ParameterType;
import org.springframework.cache.CacheManager;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * Verifies the cache wiring (hit, eviction, off switch) with a minimal Spring context and
 * mocked repositories; no database is involved.
 */
class CacheConfigTest {

    private AnnotationConfigApplicationContext context;

    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void should_hitDatabaseOnce_when_parameterReadTwice() {
        // given
        ParameterRepository repository = parameterRepository("AUDIT_RETENTION_DAYS", "30");
        ParameterService service = startWith(repository, true).getBean(ParameterService.class);

        // when
        service.findByCode("AUDIT_RETENTION_DAYS");
        service.findByCode("AUDIT_RETENTION_DAYS");

        // then
        verify(repository, times(1)).findByCode("AUDIT_RETENTION_DAYS");
    }

    @Test
    void should_reloadParameter_when_parameterDeleted() {
        // given
        ParameterRepository repository = parameterRepository("MAX_ITEMS", "10");
        ParameterService service = startWith(repository, true).getBean(ParameterService.class);
        service.findByCode("MAX_ITEMS");

        // when
        service.delete("MAX_ITEMS");
        service.findByCode("MAX_ITEMS");

        // then
        verify(repository, times(3)).findByCode("MAX_ITEMS");
    }

    @Test
    void should_evictOldAndNewCode_when_parameterRenamed() {
        // given
        ParameterRepository repository = parameterRepository("OLD_CODE", "1");
        when(repository.save(any(Parameter.class))).thenAnswer(invocation -> invocation.getArgument(0));
        AnnotationConfigApplicationContext ctx = startWith(repository, true);
        ParameterService service = ctx.getBean(ParameterService.class);
        service.findByCode("OLD_CODE");
        ctx.getBean(CacheManager.class).getCache(CacheConfig.PARAMETERS).put("NEW_CODE", "stale");

        // when
        service.update("OLD_CODE", new ParameterDTO(null, " NEW_CODE ", null, "2", ParameterType.STRING,
                true, null, null));

        // then
        var cache = ctx.getBean(CacheManager.class).getCache(CacheConfig.PARAMETERS);
        assertThat(cache.get("OLD_CODE")).isNull();
        assertThat(cache.get("NEW_CODE")).isNull();
    }

    @Test
    void should_alwaysHitDatabase_when_cacheDisabled() {
        // given
        ParameterRepository repository = parameterRepository("MAX_ITEMS", "10");
        AnnotationConfigApplicationContext ctx = startWith(repository, false);
        ParameterService service = ctx.getBean(ParameterService.class);

        // when
        service.findByCode("MAX_ITEMS");
        service.findByCode("MAX_ITEMS");

        // then
        assertThat(ctx.getBean(CacheManager.class)).isInstanceOf(NoOpCacheManager.class);
        verify(repository, times(2)).findByCode("MAX_ITEMS");
    }

    @Test
    void should_registerDeclaredCaches_when_cacheEnabled() {
        // given
        AnnotationConfigApplicationContext ctx = startWith(parameterRepository("A", "1"), true);

        // when
        CacheManager manager = ctx.getBean(CacheManager.class);

        // then
        assertThat(manager.getCacheNames())
                .contains(CacheConfig.PARAMETERS, CacheConfig.REPORT_DEFINITIONS);
    }

    @Test
    void should_cacheAndEvictReportDefinition_when_readThenSaved() {
        // given
        ReportRepository reportRepository = mock(ReportRepository.class);
        ReportDefinitionRepository definitionRepository = mock(ReportDefinitionRepository.class);
        Report report = new Report();
        report.setId(7L);
        when(reportRepository.findById(7L)).thenReturn(Optional.of(report));
        ReportDefinition entity = new ReportDefinition();
        entity.setReport(report);
        entity.setSchemaVersion(1);
        entity.setDefinition("{}");
        when(definitionRepository.findByReportId(7L)).thenReturn(Optional.of(entity));

        context = new AnnotationConfigApplicationContext();
        context.registerBean(CacheProperties.class);
        context.registerBean(ReportRepository.class, () -> reportRepository);
        context.registerBean(ReportDefinitionRepository.class, () -> definitionRepository);
        context.registerBean(ReportDefinitionValidator.class, () -> mock(ReportDefinitionValidator.class));
        context.registerBean(ReportParameterConverter.class, () -> mock(ReportParameterConverter.class));
        context.registerBean(ReportQueryExecutor.class, () -> mock(ReportQueryExecutor.class));
        context.register(CacheConfig.class, ReportDefinitionService.class);
        context.refresh();
        ReportDefinitionService service = context.getBean(ReportDefinitionService.class);

        // when
        service.findByReportId(7L);
        service.findByReportId(7L);

        // then
        verify(definitionRepository, times(1)).findByReportId(7L);
        verify(reportRepository, times(1)).findById(any());
    }

    @Test
    void should_parseDefinitionOnce_when_loadedTwice() {
        // given
        ReportDefinitionRepository definitionRepository = mock(ReportDefinitionRepository.class);
        ReportDefinitionValidator validator = mock(ReportDefinitionValidator.class);
        ReportDefinition entity = new ReportDefinition();
        entity.setDefinition("{}");
        when(definitionRepository.findByReportId(7L)).thenReturn(Optional.of(entity));
        ReportDefinitionDocument document = mock(ReportDefinitionDocument.class);
        when(validator.validate("{}")).thenReturn(new ReportDefinitionValidation(List.of(), document));
        ReportDefinitionLoader loader = loaderContext(definitionRepository, validator);

        // when
        Optional<ReportDefinitionDocument> first = loader.load(7L);
        Optional<ReportDefinitionDocument> second = loader.load(7L);

        // then
        assertThat(first).containsSame(document);
        assertThat(second).containsSame(document);
        verify(definitionRepository, times(1)).findByReportId(7L);
        verify(validator, times(1)).validate("{}");
    }

    @Test
    void should_notCacheFailure_when_storedDefinitionInvalid() {
        // given
        ReportDefinitionRepository definitionRepository = mock(ReportDefinitionRepository.class);
        ReportDefinitionValidator validator = mock(ReportDefinitionValidator.class);
        ReportDefinition entity = new ReportDefinition();
        entity.setDefinition("bad");
        when(definitionRepository.findByReportId(8L)).thenReturn(Optional.of(entity));
        when(validator.validate("bad")).thenReturn(new ReportDefinitionValidation(List.of("error"), null));
        ReportDefinitionLoader loader = loaderContext(definitionRepository, validator);

        // when / then
        assertThatThrownBy(() -> loader.load(8L)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> loader.load(8L)).isInstanceOf(IllegalStateException.class);
        verify(definitionRepository, times(2)).findByReportId(8L);
    }

    private ReportDefinitionLoader loaderContext(ReportDefinitionRepository repository,
            ReportDefinitionValidator validator) {
        context = new AnnotationConfigApplicationContext();
        context.registerBean(CacheProperties.class);
        context.registerBean(ReportDefinitionRepository.class, () -> repository);
        context.registerBean(ReportDefinitionValidator.class, () -> validator);
        context.register(CacheConfig.class, ReportDefinitionLoader.class);
        context.refresh();
        return context.getBean(ReportDefinitionLoader.class);
    }

    private AnnotationConfigApplicationContext startWith(ParameterRepository repository, boolean enabled) {
        context = new AnnotationConfigApplicationContext();
        CacheProperties properties = new CacheProperties();
        properties.setEnabled(enabled);
        context.registerBean(CacheProperties.class, () -> properties);
        context.registerBean(ParameterRepository.class, () -> repository);
        context.register(CacheConfig.class, ParameterService.class);
        context.refresh();
        return context;
    }

    private static ParameterRepository parameterRepository(String code, String value) {
        ParameterRepository repository = mock(ParameterRepository.class);
        Parameter parameter = new Parameter();
        parameter.setId(1L);
        parameter.setCode(code);
        parameter.setValue(value);
        parameter.setType(ParameterType.STRING);
        when(repository.findByCode(code)).thenReturn(Optional.of(parameter));
        return repository;
    }
}
