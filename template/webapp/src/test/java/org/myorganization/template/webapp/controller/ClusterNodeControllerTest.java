package org.myorganization.template.webapp.controller;

import java.lang.reflect.Method;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.service.ClusterNodeService;
import org.myorganization.template.domain.dto.ClusterNodeDTO;
import org.myorganization.template.domain.enums.NodeStatus;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.MethodNotAllowedException;
import org.myorganization.template.webapp.dto.SetMasterRequest;
import org.myorganization.template.webapp.exceptions.GlobalExceptionHandler;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Unit tests for {@link ClusterNodeControllerImpl}.
 */
class ClusterNodeControllerTest {

    private ClusterNodeService clusterNodeService;
    private ClusterNodeControllerImpl clusterController;
    private MockMvc mockMvc;

    private static final String NODES_URL = "/api/v1/administration/cluster/nodes";

    @BeforeEach
    void setUp() {
        clusterNodeService = mock(ClusterNodeService.class);
        clusterController = new ClusterNodeControllerImpl(clusterNodeService);
        mockMvc = MockMvcBuilders.standaloneSetup(clusterController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    // =====================================================================
    // MockMvc tests: extended node information (list vs detail)
    // =====================================================================

    @Test
    void findAllNodesMvc_shouldNotExposeExtendedFieldsWithValue() throws Exception {
        when(clusterNodeService.findAllNodes()).thenReturn(List.of(sampleNode(1L, true)));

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
        when(clusterNodeService.findNodeById(1L)).thenReturn(sampleDetailNode(1L));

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
        when(clusterNodeService.findNodeById(99L)).thenThrow(new EntityNotFoundException("ClusterNode", 99L));

        mockMvc.perform(get(NODES_URL + "/99").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void nodeReadEndpoints_shouldRemainUnsecuredInControllerAndDelegateToSecurityConfig() throws Exception {
        // Authorization is centralized in SecurityConfig (GET nodes requires
        // CLUSTER_NODE_READ or CLUSTER_NODE_WRITE); the controller must not add its own rules.
        for (String methodName : List.of("findAllNodes", "findNodeById")) {
            Method method = java.util.Arrays.stream(ClusterNodeController.class.getDeclaredMethods())
                    .filter(m -> m.getName().equals(methodName))
                    .findFirst()
                    .orElseThrow();
            assertThat(method.getAnnotation(PreAuthorize.class)).isNull();
            assertThat(method.getAnnotation(GetMapping.class)).isNotNull();

            Method implMethod = java.util.Arrays.stream(ClusterNodeControllerImpl.class.getDeclaredMethods())
                    .filter(m -> m.getName().equals(methodName))
                    .findFirst()
                    .orElseThrow();
            assertThat(implMethod.getAnnotation(PreAuthorize.class)).isNull();
        }
        assertThat(ClusterNodeController.class.getAnnotation(PreAuthorize.class)).isNull();
        assertThat(ClusterNodeControllerImpl.class.getAnnotation(PreAuthorize.class)).isNull();
    }

    // =====================================================================
    // Node endpoint tests
    // =====================================================================

    @Test
    void findAllNodes_shouldReturnListOfNodes() {
        ClusterNodeDTO node = sampleNode(1L, true);
        when(clusterNodeService.findAllNodes()).thenReturn(List.of(node));

        ResponseEntity<List<ClusterNodeDTO>> response = clusterController.findAllNodes();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody()).hasSize(1);
        assertThat(response.getBody().getFirst().hostname()).isEqualTo("node-1");
    }

    @Test
    void findAllNodes_empty_shouldReturnEmptyList() {
        when(clusterNodeService.findAllNodes()).thenReturn(List.of());

        ResponseEntity<List<ClusterNodeDTO>> response = clusterController.findAllNodes();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody()).isEmpty();
    }

    @Test
    void findNodeById_shouldReturnNode() {
        ClusterNodeDTO node = sampleNode(1L, true);
        when(clusterNodeService.findNodeById(1L)).thenReturn(node);

        ResponseEntity<ClusterNodeDTO> response = clusterController.findNodeById(1L);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isEqualTo(1L);
        assertThat(response.getBody().master()).isTrue();
    }

    @Test
    void findNodeById_notFound_shouldThrowEntityNotFoundException() {
        when(clusterNodeService.findNodeById(99L)).thenThrow(new EntityNotFoundException("ClusterNode", 99L));

        assertThatThrownBy(() -> clusterController.findNodeById(99L))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void updateMaster_shouldReturnUpdatedNode() {
        ClusterNodeDTO updated = sampleNode(1L, true);
        when(clusterNodeService.setMaster(1L)).thenReturn(updated);

        SetMasterRequest request = new SetMasterRequest(true);
        ResponseEntity<ClusterNodeDTO> response = clusterController.updateMaster(1L, request);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().master()).isTrue();
        verify(clusterNodeService).setMaster(1L);
    }

    @Test
    void updateMaster_notFound_shouldThrowEntityNotFoundException() {
        when(clusterNodeService.setMaster(99L)).thenThrow(new EntityNotFoundException("ClusterNode", 99L));

        SetMasterRequest request = new SetMasterRequest(true);
        assertThatThrownBy(() -> clusterController.updateMaster(99L, request))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void createNode_shouldThrowMethodNotAllowedException() {
        ClusterNodeDTO dto = sampleNode(null, false);
        when(clusterNodeService.createNode(dto)).thenThrow(
                new MethodNotAllowedException("Cluster node creation is not allowed. Nodes are auto-registered by the system."));

        assertThatThrownBy(() -> clusterController.createNode(dto))
                .isInstanceOf(MethodNotAllowedException.class)
                .hasMessageContaining("not allowed");
    }

    @Test
    void deleteNode_shouldThrowMethodNotAllowedException() {
        doThrow(new MethodNotAllowedException("Cluster node deletion is not allowed."))
                .when(clusterNodeService).deleteNode(1L);

        assertThatThrownBy(() -> clusterController.deleteNode(1L))
                .isInstanceOf(MethodNotAllowedException.class)
                .hasMessageContaining("not allowed");
    }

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

}
