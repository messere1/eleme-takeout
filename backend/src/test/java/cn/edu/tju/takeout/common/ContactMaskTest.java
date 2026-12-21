package cn.edu.tju.takeout.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ContactMaskTest {
    @Test
    void preservesRoleSpecificFallbacks() {
        assertThat(ContactMask.adminPhone(null)).isEmpty();
        assertThat(ContactMask.orderPhone(null)).isNull();
        assertThat(ContactMask.adminPhone("123")).isEqualTo("***");
        assertThat(ContactMask.orderPhone("123")).isEqualTo("123");
    }

    @Test
    void masksPhoneAndAddress() {
        assertThat(ContactMask.adminPhone(" 13812345678 ")).isEqualTo("138****5678");
        assertThat(ContactMask.orderPhone("13812345678")).isEqualTo("138****5678");
        assertThat(ContactMask.orderAddress("天津大学食堂")).isEqualTo("天津****食堂");
    }
}
