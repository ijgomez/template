package org.myorganization.template.domain.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for the {@link Profile2ReportPK} composite key contract
 * ({@code equals} / {@code hashCode}), which JPA relies on to identify rows.
 */
class Profile2ReportPKTest {

    @Test
    @DisplayName("Keys with the same profile and report ids are equal and share hashCode")
    void equalWhenSameComponents() {
        Profile2ReportPK a = new Profile2ReportPK(1L, 2L);
        Profile2ReportPK b = new Profile2ReportPK(1L, 2L);

        assertThat(a).isEqualTo(b).hasSameHashCodeAs(b);
    }

    @Test
    @DisplayName("Keys differing in any component are not equal")
    void notEqualWhenComponentsDiffer() {
        Profile2ReportPK base = new Profile2ReportPK(1L, 2L);

        assertThat(base).isNotEqualTo(new Profile2ReportPK(9L, 2L))
                .isNotEqualTo(new Profile2ReportPK(1L, 9L));
    }

    @Test
    @DisplayName("equals is reflexive, null-safe and type-safe")
    void equalsContractEdgeCases() {
        Profile2ReportPK key = new Profile2ReportPK(1L, 2L);

        assertThat(key).isEqualTo(key).isNotEqualTo(null).isNotEqualTo("not-a-key");
    }

    @Test
    @DisplayName("Two default-constructed keys are equal (both components null)")
    void defaultKeysAreEqual() {
        assertThat(new Profile2ReportPK()).isEqualTo(new Profile2ReportPK());
    }

    @Test
    @DisplayName("Accessors round-trip profile and report ids")
    void accessorsRoundTrip() {
        Profile2ReportPK key = new Profile2ReportPK();
        key.setProfileId(5L);
        key.setReportId(7L);

        assertThat(key.getProfileId()).isEqualTo(5L);
        assertThat(key.getReportId()).isEqualTo(7L);
    }
}
