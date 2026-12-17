package co.com.canalavuuna.model.sync;

import co.com.canalavuuna.model.sync.exceptions.SyncException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ManuscriptLimitsTest {

    private static final ManuscriptLimits LIMITS = new ManuscriptLimits(100, 10, 10_000, 1_000, 10, 5, 1_000, 5_000,
            50, 3, 20);

    /** Un parrafo de un PDF, con su pagina de origen. */
    private static ManuscriptBlock fromPage(int seq, String text, Integer page) {
        return new ManuscriptBlock(seq, BlockType.PARAGRAPH, List.of(ManuscriptRun.plain(text)), null, null, 0, null,
                1.5, true, false, null, null, null, page, null, List.of());
    }

    @Test
    void acceptsPdfBlocksWithTheirPageAndCountsTheirText() {
        assertThat(LIMITS.check(List.of(fromPage(0, "Capítulo 1", 1), fromPage(1, "Texto", 20)), 0)).isEqualTo(15);
    }

    @Test
    void rejectsPagesOutsideTheDocumentLimits() {
        assertThatThrownBy(() -> LIMITS.check(List.of(fromPage(0, "Texto", 21)), 0))
                .isInstanceOf(SyncException.class);
        assertThatThrownBy(() -> LIMITS.check(List.of(fromPage(0, "Texto", 0)), 0))
                .isInstanceOf(SyncException.class);
    }

    @Test
    void defaultsAllowLongBooks() {
        assertThat(ManuscriptLimits.DEFAULTS.maxPages()).isEqualTo(3_000);
    }
}
