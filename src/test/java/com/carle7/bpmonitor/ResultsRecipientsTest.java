package com.carle7.bpmonitor;

import com.carle7.bpmonitor.auth.api.ApiException;
import com.carle7.bpmonitor.results.ResultsMailService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResultsRecipientsTest {

    @Test
    void splitsOnCommasSemicolonsAndWhitespaceAndDeduplicates() {
        assertThat(ResultsMailService.parseRecipients(List.of("a@x.com, b@x.com;c@x.com\nA@x.com", "b@x.com")))
                .containsExactly("a@x.com", "b@x.com", "c@x.com", "A@x.com");
    }

    @Test
    void rejectsBadOrMissingAddresses() {
        assertThatThrownBy(() -> ResultsMailService.parseRecipients(List.of("not-an-email"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> ResultsMailService.parseRecipients(List.of("  "))).isInstanceOf(ApiException.class);
    }
}
