package kz.mezun.membership;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kz.mezun.common.CurrentUser;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Заблокированный не проходит ни на один маршрут API, даже если модуль забыл это проверить. */
@Configuration(proxyBeanMethods = false)
class BlockedUserInterceptor implements HandlerInterceptor, WebMvcConfigurer {

  private final AccessService access;

  BlockedUserInterceptor(AccessService access) {
    this.access = access;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    // /auth открыт и гостям: войти, выйти, сбросить пароль.
    registry
        .addInterceptor(this)
        .addPathPatterns("/api/v1/**")
        .excludePathPatterns("/api/v1/auth/**");
  }

  @Override
  public boolean preHandle(
      HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (CurrentUser.isPresent()) {
      access.current();
    }
    return true;
  }
}
