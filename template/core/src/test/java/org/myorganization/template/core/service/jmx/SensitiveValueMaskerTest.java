package org.myorganization.template.core.service.jmx;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class SensitiveValueMaskerTest {

    private final SensitiveValueMasker masker = new SensitiveValueMasker(
            List.of("password", "secret", "token", "credential", "key"));

    @Test
    void should_matchBySubstringIgnoringCase_when_nameContainsPattern() {
        // given the default patterns
        // when / then
        assertThat(masker.isSensitive("DbPassword")).isTrue();
        assertThat(masker.isSensitive("API_KEY")).isTrue();
        assertThat(masker.isSensitive("clientSecretValue")).isTrue();
    }

    @Test
    void should_notMatch_when_nameIsUnrelatedNullOrEmpty() {
        // when / then
        assertThat(masker.isSensitive("HeapMemoryUsage")).isFalse();
        assertThat(masker.isSensitive(null)).isFalse();
        assertThat(masker.isSensitive("")).isFalse();
    }

    @Test
    void should_ignoreCaseOfPatternsAndSkipBlankOnes_when_customPatterns() {
        // given
        final SensitiveValueMasker custom = new SensitiveValueMasker(Arrays.asList("PIN", " ", null));

        // when / then
        assertThat(custom.isSensitive("userpin")).isTrue();
        assertThat(custom.isSensitive("anything")).isFalse();
        assertThat(new SensitiveValueMasker(null).isSensitive("password")).isFalse();
    }

    @Test
    void should_exposeMaskConstant() {
        assertThat(SensitiveValueMasker.MASK).isEqualTo("******");
    }
}
