package cn.edu.tju.takeout.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest
class ControllerArchitectureTest {
    @Autowired private RequestMappingHandlerMapping requestMappingHandlerMapping;

    @Test
    void preservesExistingV1Routes() throws IOException {
        List<String> baseline = new ClassPathResource("v1-routes.txt")
                .getContentAsString(StandardCharsets.UTF_8).lines().toList();
        List<String> routes = new ArrayList<>();
        requestMappingHandlerMapping.getHandlerMethods().keySet().forEach(mapping ->
                mapping.getPatternValues().forEach(path ->
                        mapping.getMethodsCondition().getMethods().forEach(method ->
                                routes.add(method.name() + " " + path))));
        assertThat(routes).containsAll(baseline);
    }

    @Test
    void controllersDelegatePersistenceAndTransactions() {
        requestMappingHandlerMapping.getHandlerMethods().values().forEach(handler -> {
            Class<?> type = handler.getBeanType();
            if (!type.getPackageName().startsWith("cn.edu.tju.takeout.")) {
                return;
            }
            assertThat(type.isAnnotationPresent(Transactional.class)).as(type.getName()).isFalse();
            assertThat(handler.getMethodAnnotation(Transactional.class)).as(handler.toString()).isNull();
            Arrays.stream(type.getDeclaredFields()).forEach(field ->
                    assertThat(field.getType().isAnnotationPresent(Mapper.class))
                            .as(field.toString()).isFalse());
        });
    }
}
