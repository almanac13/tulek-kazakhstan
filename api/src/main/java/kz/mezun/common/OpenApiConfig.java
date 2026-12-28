package kz.mezun.common;

import io.swagger.v3.oas.models.media.Schema;
import java.util.ArrayList;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

  /**
   * Поля записей есть в JSON всегда, пустые приходят как null. Так типы в web получаются точными.
   */
  @Bean
  OpenApiCustomizer everyPropertyIsRequired() {
    return api -> {
      if (api.getComponents() == null || api.getComponents().getSchemas() == null) {
        return;
      }
      for (Schema<?> schema : api.getComponents().getSchemas().values()) {
        Map<?, ?> properties = schema.getProperties();
        if (properties != null) {
          var names = new ArrayList<String>();
          properties.keySet().forEach(name -> names.add(name.toString()));
          schema.setRequired(names);
        }
      }
    };
  }
}
