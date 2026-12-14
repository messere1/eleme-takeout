package cn.edu.tju.takeout.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PageRequestTest {
    @ParameterizedTest
    @CsvSource({"0,20", "1,0", "1,101", "2147483647,2"})
    void rejectsInvalidPageOrOffset(int page, int size) {
        assertThatThrownBy(() -> new PageRequest(page, size))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.code()).isEqualTo("VALIDATION_ERROR"));
    }

    @Test
    void preservesResponseFieldsAndRoundsUpOnlyPartialPages() {
        PageRequest request = new PageRequest(2, 100);
        assertThat(request.offset()).isEqualTo(100);
        assertThat(request.totalPages(0)).isZero();
        assertThat(request.totalPages(100)).isEqualTo(1);
        assertThat(request.result(List.of("item"), 101))
                .containsEntry("items", List.of("item"))
                .containsEntry("page", 2)
                .containsEntry("size", 100)
                .containsEntry("total", 101L)
                .containsEntry("totalPages", 2);
    }
}
