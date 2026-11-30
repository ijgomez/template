package org.myorganization.template.webapp.controller;

import java.lang.reflect.Method;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.service.ClusterJobService;
import org.myorganization.template.core.service.ClusterService;
import org.myorganization.template.domain.criteria.ClusterBlockCriteria;
import org.myorganization.template.domain.dto.ClusterBlockDTO;
import org.myorganization.template.domain.dto.ClusterJobDTO;
import org.myorganization.template.domain.dto.ClusterNodeDTO;
import org.myorganization.template.domain.dto.ClusterTaskDTO;
import org.myorganization.template.domain.enums.NodeStatus;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.MethodNotAllowedException;
import org.myorganization.template.webapp.dto.SetMasterRequest;
import org.myorganization.template.webapp.exceptions.GlobalExceptionHandler;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Unit tests for {@link ClusterControllerImpl}.
 */
class ClusterControllerTest {

    private ClusterService clusterService;
    private ClusterJobService clusterJobService;
    private ClusterControllerImpl clusterController;
    private MockMvc mockMvc;

    private static final String NODES_URL = "/api/v1/administration/cluster/nodes";

    @BeforeEach
    void setUp() {
        clusterService = mock(ClusterService.class);
        clusterJobService = mock(ClusterJobService.class);
        clusterController = new ClusterControllerImpl(clusterService, clusterJobService);
        mockMvc = MockMvcBuilders.standaloneSetup(clusterController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    // =====================================================================
    // MockMvc tests: extended node information (list vs detail)
    // =====================================================================

    @Test
    void findAllNodesMvc_shouldNotExposeExtendedFieldsWithValue() throws Exception {
        when(clusterService.findAllNodes()).thenReturn(List.of(sampleNode(1L, true)));

        mockMvc.perform(get(NODES_URL).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].hostname").value("node-1"))
                .andExpect(jsonPath("$[0].processors").doesNotExist())
                .andExpect(jsonPath("$[0].fsTotalSpace").doesNotExist())
                .andExpect(jsonPath("$[0].fsFreeSpace").doesNotExist())
                .andExpect(jsonPath("$[0].fsUsableSpace").doesNotExist())
                .andExpect(jsonPath("$[0].jvmProperties").doesNotExist())
                .andExpect(jsonPath("$[0].environmentProperties").doesNotExist());
    }

    @Test
    void findNodeByIdMvc_shouldReturnAllExtendedFields() throws Exception {
        when(clusterService.findNodeById(1L)).thenReturn(sampleDetailNode(1L));

        mockMvc.perform(get(NODES_URL + "/1").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.processors").value(8))
                .andExpect(jsonPath("$.fsTotalSpace").value(1000))
                .andExpect(jsonPath("$.fsFreeSpace").value(400))
                .andExpect(jsonPath("$.fsUsableSpace").value(350))
                .andExpect(jsonPath("$.jvmProperties['java.version']").value("21"))
                .andExpect(jsonPath("$.environmentProperties['DB_PASSWORD']").value("******"));
    }

    @Test
    void findNodeByIdMvc_unknownId_shouldReturn404() throws Exception {
        when(clusterService.findNodeById(99L)).thenThrow(new EntityNotFoundException("ClusterNode", 99L));

        mockMvc.perform(get(NODES_URL + "/99").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void nodeReadEndpoints_shouldRemainUnsecuredInControllerAndDelegateToSecurityConfig() throws Exception {
        // Authorization is centralized in SecurityConfig (GET nodes requires
        // CLUSTER_NODE_READ or CLUSTER_NODE_WRITE); the controller must not add its own rules.
        for (String methodName : List.of("findAllNodes", "findNodeById")) {
            Method method = java.util.Arrays.stream(ClusterController.class.getDeclaredMethods())
                    .filter(m -> m.getName().equals(methodName))
                    .findFirst()
                    .orElseThrow();
            assertThat(method.getAnnotation(PreAuthorize.class)).isNull();
            assertThat(method.getAnnotation(GetMapping.class)).isNotNull();

            Method implMethod = java.util.Arrays.stream(ClusterControllerImpl.class.getDeclaredMethods())
                    .filter(m -> m.getName().equals(methodName))
                    .findFirst()
                    .orElseThrow();
            assertThat(implMethod.getAnnotation(PreAuthorize.class)).isNull();
        }
        assertThat(ClusterController.class.getAnnotation(PreAuthorize.class)).isNull();
        assertThat(ClusterControllerImpl.class.getAnnotation(PreAuthorize.class)).isNull();
    }

    // =====================================================================
    // Node endpoint tests
    // =====================================================================

    @Test
    void findAllNodes_shouldReturnListOfNodes() {
        ClusterNodeDTO node = sampleNode(1L, true);
        when(clusterService.findAllNodes()).thenReturn(List.of(node));

        ResponseEntity<List<ClusterNodeDTO>> response = clusterController.findAllNodes();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody()).hasSize(1);
        assertThat(response.getBody().getFirst().hostname()).isEqualTo("node-1");
    }

    @Test
    void findAllNodes_empty_shouldReturnEmptyList() {
        when(clusterService.findAllNodes()).thenReturn(List.of());

        ResponseEntity<List<ClusterNodeDTO>> response = clusterController.findAllNodes();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody()).isEmpty();
    }

    @Test
    void findNodeById_shouldReturnNode() {
        ClusterNodeDTO node = sampleNode(1L, true);
        when(clusterService.findNodeById(1L)).thenReturn(node);

        ResponseEntity<ClusterNodeDTO> response = clusterController.findNodeById(1L);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isEqualTo(1L);
        assertThat(response.getBody().master()).isTrue();
    }

    @Test
    void findNodeById_notFound_shouldThrowEntityNotFoundException() {
        when(clusterService.findNodeById(99L)).thenThrow(new EntityNotFoundException("ClusterNode", 99L));

        assertThatThrownBy(() -> clusterController.findNodeById(99L))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void updateMaster_shouldReturnUpdatedNode() {
        ClusterNodeDTO updated = sampleNode(1L, true);
        when(clusterService.setMaster(1L)).thenReturn(updated);

        SetMasterRequest request = new SetMasterRequest(true);
        ResponseEntity<ClusterNodeDTO> response = clusterController.updateMaster(1L, request);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().master()).isTrue();
        verify(clusterService).setMaster(1L);
    }

    @Test
    void updateMaster_notFound_shouldThrowEntityNotFoundException() {
        when(clusterService.setMaster(99L)).thenThrow(new EntityNotFoundException("ClusterNode", 99L));

        SetMasterRequest request = new SetMasterRequest(true);
        assertThatThrownBy(() -> clusterController.updateMaster(99L, request))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void createNode_shouldThrowMethodNotAllowedException() {
        ClusterNodeDTO dto = sampleNode(null, false);
        when(clusterService.createNode(dto)).thenThrow(
                new MethodNotAllowedException("Cluster node creation is not allowed. Nodes are auto-registered by the system."));

        assertThatThrownBy(() -> clusterController.createNode(dto))
                .isInstanceOf(MethodNotAllowedException.class)
                .hasMessageContaining("not allowed");
    }

    @Test
    void deleteNode_shouldThrowMethodNotAllowedException() {
        doThrow(new MethodNotAllowedException("Cluster node deletion is not allowed."))
                .when(clusterService).deleteNode(1L);

        assertThatThrownBy(() -> clusterController.deleteNode(1L))
                .isInstanceOf(MethodNotAllowedException.class)
                .hasMessageContaining("not allowed");
    }

    // =====================================================================
    // Node job endpoint tests
    // =====================================================================

    @Test
    void findJobsByNode_shouldReturnListOfJobs() {
        ClusterJobDTO job = new ClusterJobDTO(1L, 10L, 1, true);
        when(clusterJobService.findJobsByNode(1L)).thenReturn(List.of(job));

        ResponseEntity<List<ClusterJobDTO>> response = clusterController.findJobsByNode(1L);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody()).hasSize(1);
        assertThat(response.getBody().getFirst().clusterTaskId()).isEqualTo(10L);
        verify(clusterJobService).findJobsByNode(1L);
    }

    @Test
    void assignJob_shouldReturnCreated() {
        ClusterJobDTO request = new ClusterJobDTO(null, 10L, 2, true);
        ClusterJobDTO created = new ClusterJobDTO(1L, 10L, 2, true);
        when(clusterJobService.assignJob(1L, request)).thenReturn(created);

        ResponseEntity<ClusterJobDTO> response = clusterController.assignJob(1L, request);

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().clusterNodeId()).isEqualTo(1L);
        assertThat(response.getBody().clusterTaskId()).isEqualTo(10L);
        verify(clusterJobService).assignJob(1L, request);
    }

    @Test
    void updateJob_shouldReturnUpdated() {
        ClusterJobDTO request = new ClusterJobDTO(null, 10L, 5, false);
        ClusterJobDTO updated = new ClusterJobDTO(1L, 10L, 5, false);
        when(clusterJobService.updateJob(1L, 10L, request)).thenReturn(updated);

        ResponseEntity<ClusterJobDTO> response = clusterController.updateJob(1L, 10L, request);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().priority()).isEqualTo(5);
        assertThat(response.getBody().enabled()).isFalse();
        verify(clusterJobService).updateJob(1L, 10L, request);
    }

    @Test
    void deleteJob_shouldReturnNoContent() {
        ResponseEntity<Void> response = clusterController.deleteJob(1L, 10L);

        assertThat(response.getStatusCode().value()).isEqualTo(204);
        verify(clusterJobService).deleteJob(1L, 10L);
    }

    @Test
    void findAllTasks_shouldReturnListOfTasks() {
        ClusterTaskDTO task = new ClusterTaskDTO(10L, "NODOS", "desc", 1, 1);
        when(clusterJobService.findAllTasks()).thenReturn(List.of(task));

        ResponseEntity<List<ClusterTaskDTO>> response = clusterController.findAllTasks();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody()).hasSize(1);
        assertThat(response.getBody().getFirst().name()).isEqualTo("NODOS");
        verify(clusterJobService).findAllTasks();
    }

    // =====================================================================
    // Block endpoint tests
    // =====================================================================

    @Test
    void findAllBlocks_shouldReturnPageOfBlocks() {
        Pageable pageable = PageRequest.of(0, 10);
        ClusterBlockDTO block = sampleBlock(1L);
        Page<ClusterBlockDTO> page = new PageImpl<>(List.of(block), pageable, 1);
        when(clusterService.findBlocksByCriteria(any(ClusterBlockCriteria.class), eq(pageable))).thenReturn(page);

        ResponseEntity<Page<ClusterBlockDTO>> response = clusterController.findAllBlocks(null, pageable);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getContent()).hasSize(1);
        assertThat(response.getBody().getContent().getFirst().name()).isEqualTo("HEARTBEAT");
    }

    @Test
    void findAllBlocks_withNameFilter_shouldPassCriteriaToService() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<ClusterBlockDTO> page = new PageImpl<>(List.of(), pageable, 0);
        when(clusterService.findBlocksByCriteria(any(ClusterBlockCriteria.class), eq(pageable))).thenReturn(page);

        ResponseEntity<Page<ClusterBlockDTO>> response = clusterController.findAllBlocks("HEART", pageable);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        verify(clusterService).findBlocksByCriteria(any(ClusterBlockCriteria.class), eq(pageable));
    }

    @Test
    void countBlocks_shouldReturnTotalCount() {
        when(clusterService.countBlocksByCriteria(any(ClusterBlockCriteria.class))).thenReturn(5L);

        ResponseEntity<Long> response = clusterController.countBlocks(null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(5L);
    }

    @Test
    void countBlocks_withNameFilter_shouldPassCriteriaToService() {
        when(clusterService.countBlocksByCriteria(any(ClusterBlockCriteria.class))).thenReturn(2L);

        ResponseEntity<Long> response = clusterController.countBlocks("HEART");

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(2L);
    }

    @Test
    void findBlockById_shouldReturnBlock() {
        ClusterBlockDTO block = sampleBlock(1L);
        when(clusterService.findBlockById(1L)).thenReturn(block);

        ResponseEntity<ClusterBlockDTO> response = clusterController.findBlockById(1L);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isEqualTo(1L);
        assertThat(response.getBody().name()).isEqualTo("HEARTBEAT");
    }

    @Test
    void findBlockById_notFound_shouldThrowEntityNotFoundException() {
        when(clusterService.findBlockById(99L)).thenThrow(new EntityNotFoundException("ClusterBlock", 99L));

        assertThatThrownBy(() -> clusterController.findBlockById(99L))
                .isInstanceOf(EntityNotFoundException.class);
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private ClusterNodeDTO sampleNode(Long id, boolean master) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new ClusterNodeDTO(
                id,
                NodeStatus.ACTIVE,
                "node-1",
                "192.168.1.100",
                master,
                1024L * 1024 * 256,
                1024L * 1024 * 768,
                1024L * 1024 * 1024,
                now,
                now,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    private ClusterNodeDTO sampleDetailNode(Long id) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new ClusterNodeDTO(
                id,
                NodeStatus.ACTIVE,
                "node-1",
                "192.168.1.100",
                true,
                1024L * 1024 * 256,
                1024L * 1024 * 768,
                1024L * 1024 * 1024,
                now,
                now,
                8,
                1000L,
                400L,
                350L,
                "overlay (overlay) - /opt/app",
                Map.of("java.version", "21"),
                Map.of("DB_PASSWORD", "******")
        );
    }

    private ClusterBlockDTO sampleBlock(Long id) {
        return new ClusterBlockDTO(
                id,
                "HEARTBEAT",
                OffsetDateTime.now(ZoneOffset.UTC),
                150L,
                50L,
                300L,
                1000L
        );
    }

}
