package interview.guide.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.VirtualThreadTaskExecutor;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * The application executor that allows Spring MVC to repeat SSE/ Astral Response Boot managed.
 */
@Configuration
public class WebMvcAsyncConfiguration implements WebMvcConfigurer {

  private final AsyncTaskExecutor mvcAsyncTaskExecutor =
      new VirtualThreadTaskExecutor("mvc-async-");

  @Override
  public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
    configurer.setTaskExecutor(mvcAsyncTaskExecutor);
  }
}
